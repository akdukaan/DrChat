package org.acornmc.drchat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WordFilterTest {
    private final WordFilter filter = new WordFilter(List.of("faggot", "shit", "卐", "kill yourself", "🖕"));

    private void assertCertain(String message) {
        WordFilter.Match match = filter.find(message);
        assertNotNull(match, message);
        assertTrue(match.certain(), message);
    }

    @ParameterizedTest
    @ValueSource(strings = {"faggot", "you FAGGOTS", "xXfaggotXx", "f4gg0t", "f@ggot", "f*ggot", "fa99ot", "faqqot", "faaaagggggooooot",
            "f.a.g.g.o.t", "f-a-g-g-o-t", "f a g g o t", "f a g g o t s", "fahggot", "fhaghgoht", "fа́ggоt", "ｆａｇｇｏｔ", "𝓯𝓪𝓰𝓰𝓸𝓽", "🅵🅰🅶🅶🅾🆃",
            "🇫🇦🇬🇬🇴🇹", "ⓕⓐⓖⓖⓞⓣ", "fɑɡɡοt", "f\u200Bag\u200Bgot", "fàggöt", "hello 卐", "hey 🖕🖕", "卐卐卐", "sh1t", "5h!t", "$h|t", "bullshit",
            "s h i t", "fxaxgxgxoxt", "xfxaxgxgxoxtx", "FzAzGzGzOzT", "f1a1g1g1o1t", "fxxaxxgxxgxxoxxt", "lol fx4xgxgx0xt lol", "sxhxixt", "kill yourself", "k1ll yourself", "killyourself"})
    void catchesDisguises(String message) {
        assertCertain(message);
    }

    @ParameterizedTest
    @ValueSource(strings = {"fag got", "fa ggot", "f aggot", "fagg ots", "f4990t"})
    void suspectsPiecedTogetherWords(String message) {
        WordFilter.Match match = filter.find(message);
        assertNotNull(match, message);
        assertFalse(match.certain(), message);
    }

    @ParameterizedTest
    @ValueSource(strings = {"class", "grass and glass", "it was a pass", "this hit me", "that's hit hard", "yes.hit it", "wash it", "as soon as so",
            "forget it", "", " ", "skill yourselves", "push it", "2 + 2 = 4!!!", "1000000", "faggo", "fxaxgxoxt", "fxaygzgxoxt", "banana", "nice 🔥👍", "5417", "-5417 64 5417", "5 4 1 7", "I got 5 hits", "%s/%s", "%s's", "assume"})
    void leavesNormalMessagesAlone(String message) {
        assertNull(filter.find(message), message);
    }

    @Test
    void numbersAreNotWords() {
        WordFilter numbers = new WordFilter(List.of("slit"));
        assertNull(numbers.find("5117"));
        assertNull(numbers.find("5 1 1 7"));
        assertFalse(numbers.find("511t").certain());
    }

    @Test
    void doubleLettersMatter() {
        assertNull(new WordFilter(List.of("nigger", "nigga")).find("Niger, Nigeria, and a nightly trigger"));
    }

    @Test
    void findsWordsSplitBetweenMessages() {
        assertNotNull(filter.findSplit(List.of("fag"), "got"));
        assertNotNull(filter.findSplit(List.of("f", "a", "g", "g", "o"), "t"));
        assertNull(filter.findSplit(List.of(), "got"));
        assertNull(filter.findSplit(List.of("faggot"), "hello"));
        assertNull(filter.findSplit(List.of("this"), "hit me"));
        assertFalse(filter.findSplit(List.of("fag"), "got").certain());
    }

    @Test
    void staysFastOnMessagesMadeToBeSlow() {
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
            for (String piece : List.of("f", "fa", "f!", "!|1l", "f a ", "sh1!")) {
                filter.find(piece.repeat(4000 / piece.length()));
            }
        });
    }
}
