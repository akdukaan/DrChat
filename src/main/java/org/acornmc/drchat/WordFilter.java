package org.acornmc.drchat;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Finds blocked words, including ones disguised with lookalike characters, stretched letters, punctuation, or spaces.
 */
public class WordFilter {

    /**
     * @param word    The blocked word that was found
     * @param certain False if it was pieced together from separate words or messages, so it might be a coincidence
     */
    public record Match(String word, boolean certain) {
    }

    // What people type instead of each letter. The * is for censored vowels.
    private static final Map<Character, String> LOOKALIKES = Map.ofEntries(
            Map.entry('a', "a4@^*"), Map.entry('b', "b8"), Map.entry('c', "c("), Map.entry('e', "e3*"),
            Map.entry('g', "g69q"), Map.entry('i', "i1!|ly*"), Map.entry('l', "l1!|i"), Map.entry('o', "o0*"),
            Map.entry('s', "s5$z"), Map.entry('t', "t7+"), Map.entry('u', "uv*"), Map.entry('z', "z2s"));

    // Characters from other alphabets that look like a letter and that Unicode doesn't consider equivalent to it
    private static final String FOREIGN = "аạɑαеєɛεǝіıιɩᴉоοσрρсϲуγхχѕјһԁɡƃкκмтτпηոνυʋɹгßøłđ€¢£¡";
    private static final String FOREIGN_AS = "aaaaeeeeeiiiiioooppccyyxxsjhdggkkmttnnnvuurrsoldecli";

    private static final Set<String> ENDINGS = Set.of("", "s", "z", "es", "ed", "er", "ers", "ing", "y");
    private static final int MAX_GAP = 3;
    private static final int MAX_LENGTH = 80;

    private final List<Word> words = new ArrayList<>();

    /**
     * @param blocked Words to block, even inside other words
     */
    public WordFilter(Collection<String> blocked) {
        for (String word : blocked) add(word);
    }

    private void add(String text) {
        String normalized = normalize(text).strip();
        String letters = normalized.replaceAll("\\s", "");
        if (letters.isEmpty()) return;

        // Double letters have to stay doubled, otherwise the country Niger would be blocked for example
        List<String> lookalikes = new ArrayList<>();
        List<Integer> counts = new ArrayList<>();
        for (int i = 0; i < letters.length(); i++) {
            char letter = letters.charAt(i);
            if (i > 0 && letters.charAt(i - 1) == letter) {
                counts.set(counts.size() - 1, counts.get(counts.size() - 1) + 1);
            } else {
                lookalikes.add(LOOKALIKES.getOrDefault(letter, String.valueOf(letter)));
                counts.add(1);
            }
        }
        words.add(new Word(text, lookalikes, counts, letters.length(), letters.length() != normalized.length()));
    }

    private record Word(String text, List<String> lookalikes, List<Integer> counts, int length, boolean phrase) {
    }

    /**
     * Find a blocked word in a message
     *
     * @return The match, or null if there isn't one
     */
    public Match find(String message) {
        return find(normalize(message), -1);
    }

    /**
     * Find a blocked word that was split between a message and the ones before it
     */
    public Match findSplit(List<String> previous, String message) {
        if (previous.isEmpty()) return null;
        String before = normalize(String.join(" ", previous)) + " ";
        return find(before + normalize(message), before.length());
    }

    private Match find(String text, int boundary) {
        Match uncertain = null;
        for (Word word : words) {
            for (int start = 0; start < (boundary == -1 ? text.length() : boundary); start++) {
                if (word.lookalikes.get(0).indexOf(text.charAt(start)) == -1) continue;
                if (boundary == -1 && hasFillers(text, word, start)) return new Match(word.text, true);
                Match match = matchAt(text, word, start, boundary);
                if (match == null) continue;
                if (match.certain) return match;
                uncertain = match;
            }
        }
        return uncertain;
    }

    /**
     * Check for a word with the same character added between every letter, like bxaxdxwxoxrxd or bxxaxxdxxwxxoxxrxxd
     */
    private boolean hasFillers(String text, Word word, int start) {
        // Short words could be spelled like this by coincidence
        if (word.length < 4) return false;
        for (int fillers = 1; fillers <= MAX_GAP; fillers++) {
            int last = start + (word.length - 1) * (fillers + 1);
            if (last >= text.length()) return false;
            char filler = text.charAt(start + 1);
            if (!Character.isLetterOrDigit(filler)) return false;

            boolean matches = true;
            int real = 0;
            int position = start;
            for (int letter = 0; matches && letter < word.counts.size(); letter++) {
                for (int count = 0; matches && count < word.counts.get(letter); count++) {
                    char c = text.charAt(position);
                    matches = word.lookalikes.get(letter).indexOf(c) != -1;
                    if (Character.isLetter(c)) real++;
                    for (int i = 1; matches && i <= fillers && position + i < last; i++) {
                        matches = text.charAt(position + i) == filler;
                    }
                    position += fillers + 1;
                }
            }
            if (matches && real * 2 >= word.length) return true;
        }
        return false;
    }

    /**
     * Walk through the text while tracking every way it could be spelling the word so far. This takes the same time no
     * matter what's typed, while a regex this flexible could be made to hang the server.
     */
    private Match matchAt(String text, Word word, int start, int boundary) {
        int letters = word.counts.size();
        int maxCount = word.counts.stream().max(Integer::compare).orElse(1);
        // [which letter][how many of it][characters skipped since][whether anything but an extra h was skipped]
        boolean[][][][] states = new boolean[letters][maxCount + 1][MAX_GAP + 1][2];
        states[0][1][0][0] = true;
        Match uncertain = check(text, word, start, start, states, boundary);
        if (uncertain != null && uncertain.certain) return uncertain;

        int end = Math.min(text.length(), start + MAX_LENGTH);
        for (int i = start + 1; i < end; i++) {
            char c = text.charAt(i);
            boolean space = Character.isWhitespace(c);
            boolean punctuation = !space && !Character.isLetterOrDigit(c);
            boolean filler = c == 'h' && word.length >= 5;
            boolean[][][][] next = new boolean[letters][maxCount + 1][MAX_GAP + 1][2];
            boolean alive = false;
            for (int letter = 0; letter < letters; letter++) {
                int needed = word.counts.get(letter);
                for (int count = 1; count <= needed; count++) {
                    for (int gap = 0; gap <= MAX_GAP; gap++) {
                        for (int gapped = 0; gapped < 2; gapped++) {
                            if (!states[letter][count][gap][gapped]) continue;
                            if (word.lookalikes.get(letter).indexOf(c) != -1) {
                                next[letter][Math.min(count + 1, needed)][0][gapped] = alive = true;
                            }
                            if (count == needed && letter + 1 < letters && word.lookalikes.get(letter + 1).indexOf(c) != -1) {
                                next[letter + 1][1][0][gapped] = alive = true;
                            }
                            if (gap < MAX_GAP && (space || punctuation || filler)) {
                                next[letter][count][gap + 1][filler ? gapped : 1] = alive = true;
                            }
                        }
                    }
                }
            }
            if (!alive) break;
            states = next;
            Match match = check(text, word, start, i, states, boundary);
            if (match == null) continue;
            if (match.certain) return match;
            uncertain = match;
        }
        return uncertain;
    }

    private Match check(String text, Word word, int start, int last, boolean[][][][] states, int boundary) {
        if (boundary != -1 && last < boundary) return null;
        int letter = word.counts.size() - 1;
        boolean[][] finished = states[letter][word.counts.get(letter)];
        if (!finished[0][0] && !finished[0][1]) return null;

        // Numbers can look like words, so don't block those, and don't be too sure about words that are mostly numbers
        String found = text.substring(start, last + 1);
        long real = found.chars().filter(WordFilter::isReal).count();
        if (real == 0) return null;
        boolean certain = boundary == -1 && real * 2 >= Math.min(found.length(), word.length);
        if (finished[0][0]) return new Match(word.text, certain);

        // A word with gaps has to start and end where words do, so "this hit" isn't mistaken for a swear
        if (!startsWord(text, start) || !endsWord(text, last)) return null;
        String[] pieces = found.split("\\s+");
        if (pieces.length == 1 || word.phrase) return new Match(word.text, certain);
        boolean spelledOut = true;
        for (String piece : pieces) {
            if (piece.length() > 1) spelledOut = false;
        }
        if (!spelledOut) {
            // Things like "5 hits" are normal
            for (String piece : pieces) {
                if (piece.chars().noneMatch(WordFilter::isReal)) return null;
            }
            if (word.length < 4) return null;
        }
        return new Match(word.text, spelledOut && certain);
    }

    private static boolean startsWord(String text, int start) {
        int i = start - 1;
        // The s in "it's" doesn't start a word
        if (i >= 0 && isApostrophe(text.charAt(i))) i--;
        return i < 0 || !Character.isLetterOrDigit(text.charAt(i));
    }

    private static boolean endsWord(String text, int last) {
        int end = last + 1;
        while (end < text.length() && Character.isLetterOrDigit(text.charAt(end))) end++;
        return ENDINGS.contains(text.substring(last + 1, end));
    }

    private static boolean isApostrophe(char c) {
        return c == '\'' || c == '\u2019' || c == '`';
    }

    // Emoji and symbols count too, since they can be blocked
    private static boolean isReal(int c) {
        return Character.isLetter(c) || Character.getType(c) == Character.SURROGATE || Character.getType(c) == Character.OTHER_SYMBOL;
    }

    /**
     * Turn fancy fonts, accents, and letters from other alphabets into plain lowercase letters
     */
    static String normalize(String text) {
        StringBuilder result = new StringBuilder();
        Normalizer.normalize(Util.removeFancyChat(text), Normalizer.Form.NFKD).codePoints().forEach(c -> {
            // Accents and invisible characters
            int type = Character.getType(c);
            if (type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK || type == Character.FORMAT) return;
            // Letters in circles and squares, and flag emoji letters
            for (int first : new int[]{0x1F150, 0x1F170, 0x1F1E6}) {
                if (c >= first && c < first + 26) c = 'a' + c - first;
            }
            c = Character.toLowerCase(c);
            int foreign = FOREIGN.indexOf(c);
            if (foreign != -1) c = FOREIGN_AS.charAt(foreign);
            result.appendCodePoint(c);
        });
        return result.toString().toLowerCase(Locale.ROOT);
    }
}
