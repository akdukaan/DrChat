package org.acornmc.drchat;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Deque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Spigot doesn't have Adventure, so messages are sent as strings with color codes
@SuppressWarnings("deprecation")
public class Util {
    static final boolean HAS_ADVENTURE = hasAdventure();
    private static final Pattern HEX_COLOR = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final Pattern LEGACY_CODE = Pattern.compile("&([0-9A-FK-ORXa-fk-orx])");
    private static final Pattern PLACEHOLDER = Pattern.compile("%[a-z]+%");

    // Chat is handled on other threads, so these need to be thread safe
    private static final Set<UUID> staffchatToggled = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> recentlyRewarded = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Integer> recentlyTalked = new ConcurrentHashMap<>();
    private static final Map<Object, Deque<RecentMessage>> recentMessages = new ConcurrentHashMap<>();
    private static final long SPLIT_SWEAR_MILLIS = 15_000;
    private static volatile boolean isChatFrozen = false;

    private static boolean hasAdventure() {
        try {
            Class.forName("net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer");
            return true;
        } catch (ClassNotFoundException ex) {
            return false;
        }
    }

    /**
     * Log a message to the console
     *
     * @param message
     */
    public static void log(String message) {
        DrChat.getInstance().getLogger().info(message);
    }

    /**
     * Colorize a String
     *
     * @param string String to colorize
     * @return Colorized String
     */
    public static String colorize(String string) {
        if (string == null) {
            return "";
        }
        Matcher matcher = HEX_COLOR.matcher(string);
        string = matcher.replaceAll(match -> "&x" + match.group(1).replaceAll("(.)", "&$1"));
        return LEGACY_CODE.matcher(string).replaceAll(match -> "\u00A7" + match.group(1).toLowerCase(Locale.ROOT));
    }

    /**
     * Sends a message to a recipient
     *
     * @param recipient Recipient of message
     * @param message   Message to send
     */
    public static void send(CommandSender recipient, String message) {
        if (recipient != null) {
            for (String part : message.split("\n")) {
                recipient.sendMessage(colorize(part));
            }
        }
    }

    public static int countCaps(String string) {
        int numCaps = 0;
        for (int i = 0; i < string.length(); i++) {
            char c = string.charAt(i);
            if (Character.isUpperCase(c)) {
                numCaps++;
            }
        }
        return numCaps;
    }

    public static String removeCaps(String string) {
        return string.toLowerCase(Locale.ROOT);
    }

    public static int countMaxRepeats(String string) {
        int maxRepeatLength = 0;
        int thisRepeatLength = 1;
        for (int i = 0; i < string.length() - 1; i++) {
            if (!Character.isDigit(string.charAt(i)) && string.charAt(i) == string.charAt(i+1)) {
                thisRepeatLength++;
            } else {
                if (thisRepeatLength > maxRepeatLength) {
                    maxRepeatLength = thisRepeatLength;
                }
                thisRepeatLength = 1;
            }
        }
        return Math.max(maxRepeatLength, thisRepeatLength);
    }

    public static String removeRepeats(String string) {
        if (string.length() == 0) {
            return string;
        }
        char currentChar = string.charAt(0);
        int repeatCounter = 1;
        for (int i = 1; i < string.length(); i++) {
            if (string.charAt(i) == currentChar) {
                repeatCounter++;
                if (repeatCounter >= 3 && !Character.isDigit(currentChar)) {
                    string = string.substring(0, i) + string.substring(i + 1);
                    i--;
                }
            } else {
                currentChar = string.charAt(i);
                repeatCounter = 1;
            }
        }
        return string;
    }

    /**
     * Find a swear in a message
     *
     * @return The match, or null if there isn't one
     */
    public static WordFilter.Match findSwear(String message) {
        // Also check without fancy characters, or they could be used to get around the filter
        String normalized = removeFancyChat(message);
        for (Pattern swear : Config.SWEARS) {
            if (swear.matcher(message).matches() || swear.matcher(normalized).matches()) {
                return new WordFilter.Match(swear.pattern(), true);
            }
        }
        return Config.WORD_FILTER.find(message);
    }

    /**
     * Find a swear in a message, or one split between it and what the same person said just before.
     * Only call this once per message.
     *
     * @param sender Something unique to who sent the message
     */
    public static WordFilter.Match findSwear(Object sender, String message) {
        long now = System.currentTimeMillis();
        recentMessages.values().removeIf(messages -> messages.peekLast() == null || now - messages.peekLast().time > SPLIT_SWEAR_MILLIS);
        WordFilter.Match match = findSwear(message);
        if (match != null) return match;

        Deque<RecentMessage> recent = recentMessages.computeIfAbsent(sender, key -> new ConcurrentLinkedDeque<>());
        recent.removeIf(old -> now - old.time > SPLIT_SWEAR_MILLIS);
        match = Config.WORD_FILTER.findSplit(recent.stream().map(RecentMessage::text).toList(), message);
        // Blocked messages were never seen, so they can't be part of a split word
        if (match == null) {
            recent.add(new RecentMessage(message, now));
            while (recent.size() > 10) recent.poll();
        }
        return match;
    }

    private record RecentMessage(String text, long time) {
    }

    public static String filterMessage(String string) {
        if (Util.countCaps(string) > 15) {
            string = Util.removeCaps(string);
        }

        if (Util.countMaxRepeats(string) > 4) {
            string = Util.removeRepeats(string);
        }

        string = removeFancyChat(string);

        return string;
    }

    public static void notifyCancelled(String author, String message, WordFilter.Match match) {
        String reason = (match.certain() ? " for: " : " for possibly being: ") + match.word();
        notifyStaff(author + "'s message was cancelled" + reason);
        notifyStaff("Original: " + message);
        log(author + "'s message was cancelled" + reason);
        log("Original: " + message);
    }

    public static void notifyModified(String author) {
        notifyStaff(author + "'s message was modified");
    }

    private static void notifyStaff(String message) {
        Bukkit.broadcast(ChatColor.GRAY + message, "drchat.notify");
    }

    public static void sendStaffchat(Player player, String message) {
        Bukkit.broadcast(formatStaffchat(
                Config.MC_TO_MC_FORMAT.replace("%displayname%", player.getDisplayName()),
                colorize(message),
                "%name%", player.getName()), "drchat.staffchat");
        if (DrChat.isDiscordSRVHooked()) {
            DiscordSRVHook.sendStaffchatMCToDiscord(player, message);
        }
    }

    /**
     * Broadcast a message with links after it
     *
     * @param links What to show for each URL
     */
    static void broadcastWithLinks(String text, Map<String, String> links, String permission) {
        if (links.isEmpty()) {
            Bukkit.broadcast(text, permission);
            return;
        }
        if (HAS_ADVENTURE) {
            PaperHook.broadcastWithLinks(text, links, permission);
            return;
        }
        TextComponent component = new TextComponent(TextComponent.fromLegacyText(text));
        links.forEach((url, label) -> {
            TextComponent link = new TextComponent(label);
            link.setClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url));
            component.addExtra(link);
        });
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission(permission)) player.spigot().sendMessage(component);
        }
        Bukkit.getConsoleSender().sendMessage(component.toLegacyText());
    }

    /**
     * Fill in a staffchat format. Color codes are only parsed in the format itself, not in what gets inserted.
     *
     * @param format       The format from the config
     * @param message      What to replace %message% with. Can already be colorized.
     * @param placeholders Alternating placeholders and what to replace them with
     * @return The colorized message
     */
    static String formatStaffchat(String format, String message, String... placeholders) {
        Map<String, String> values = new HashMap<>();
        values.put("%message%", message);
        for (int i = 0; i < placeholders.length; i += 2) {
            values.put(placeholders[i], placeholders[i + 1]);
        }
        // Replace everything in one pass, so placeholders in what someone typed are left alone
        StringBuilder result = new StringBuilder();
        Matcher matcher = PLACEHOLDER.matcher(colorize(format));
        while (matcher.find()) {
            matcher.appendReplacement(result, "");
            String value = values.getOrDefault(matcher.group(), matcher.group());
            // Colors in what gets inserted shouldn't affect the rest of the format
            String colors = value.indexOf(ChatColor.COLOR_CHAR) == -1 ? "" : ChatColor.RESET + ChatColor.getLastColors(result.toString());
            result.append(value).append(colors);
        }
        return matcher.appendTail(result).toString();
    }

    public static void toggleStaffchat(Player player) {
        if (isStaffchatToggled(player.getUniqueId())) {
            send(player, Lang.STAFFCHAT_TOGGLED_OFF);
            staffchatToggled.remove(player.getUniqueId());
        } else {
            send(player, Lang.STAFFCHAT_TOGGLED_ON);
            staffchatToggled.add(player.getUniqueId());

        }
    }

    public static boolean isStaffchatToggled(UUID uuid) {
        return staffchatToggled.contains(uuid);
    }

    public static void punishForSwearing(OfflinePlayer player, WordFilter.Match match) {
        if (player == null) return;
        if (player.getName() == null) return;
        String punishment = match.certain() ? Config.SWEAR_PUNISHMENT : Config.SUSPECTED_SWEAR_PUNISHMENT;
        if (punishment.isBlank()) return;
        final String command = punishment
                .replace("%player%", player.getName());
        Runnable runnable = () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        Bukkit.getScheduler().runTask(DrChat.getInstance(), runnable);
    }

    public static boolean isTooFrequent(OfflinePlayer player) {
        UUID uuid = player.getUniqueId();
        if (recentlyTalked.getOrDefault(uuid, 0) >= 5) return true;
        recentlyTalked.merge(uuid, 1, Integer::sum);
        Bukkit.getScheduler().runTaskLater(DrChat.getInstance(), () ->
                recentlyTalked.computeIfPresent(uuid, (key, amount) -> amount > 1 ? amount - 1 : null), 100);
        return false;
    }

    public static void punishFrequency(OfflinePlayer player) {
        String playername = player.getName();
        if (playername == null) return;
        String command = Config.FREQUENCY_PUNISHMENT.replace("%player%", player.getName());
        Runnable runnable = () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        Bukkit.getScheduler().runTask(DrChat.getInstance(), runnable);
    }

    public static String removeFancyChat(String string) {
        string = string.replace("\u00AD", "");
        return string
                .replace("ᵃ", "a")
                .replace("ᵇ", "b")
                .replace("ᶜ", "c")
                .replace("ᵈ", "d")
                .replace("ᵉ", "e")
                .replace("ᶠ", "f")
                .replace("ᵍ", "g")
                .replace("ʰ", "h")
                .replace("ᶦ", "i")
                .replace("ʲ", "j")
                .replace("ᵏ", "k")
                .replace("ˡ", "l")
                .replace("ᵐ", "m")
                .replace("ⁿ", "n")
                .replace("ᵒ", "o")
                .replace("ᵖ", "p")
                .replace("ᵠ", "q")
                .replace("ʳ", "r")
                .replace("ˢ", "s")
                .replace("ᵗ", "t")
                .replace("ᵘ", "u")
                .replace("ᵛ", "v")
                .replace("ʷ", "w")
                .replace("ˣ", "x")
                .replace("ʸ", "y")
                .replace("ᶻ", "z")
                .replace("ａ", "a")
                .replace("ｂ", "b")
                .replace("ｃ", "c")
                .replace("ｄ", "d")
                .replace("ｅ", "e")
                .replace("ｆ", "f")
                .replace("ｇ", "g")
                .replace("ｈ", "h")
                .replace("ｉ", "i")
                .replace("ｊ", "j")
                .replace("ｋ", "k")
                .replace("ｌ", "l")
                .replace("ｍ", "m")
                .replace("ｎ", "n")
                .replace("ｏ", "o")
                .replace("ｐ", "p")
                .replace("ｑ", "q")
                .replace("ｒ", "r")
                .replace("ｓ", "s")
                .replace("ｔ", "t")
                .replace("ｕ", "u")
                .replace("ｖ", "v")
                .replace("ｗ", "w")
                .replace("ｘ", "x")
                .replace("ｙ", "y")
                .replace("ｚ", "z")
                .replace("Ａ", "a")
                .replace("Ｂ", "b")
                .replace("Ｃ", "c")
                .replace("Ｄ", "d")
                .replace("Ｅ", "e")
                .replace("Ｆ", "f")
                .replace("Ｇ", "g")
                .replace("Ｈ", "h")
                .replace("Ｉ", "i")
                .replace("Ｊ", "j")
                .replace("Ｋ", "k")
                .replace("Ｌ", "l")
                .replace("Ｍ", "m")
                .replace("Ｎ", "n")
                .replace("Ｏ", "o")
                .replace("Ｐ", "p")
                .replace("Ｑ", "q")
                .replace("Ｒ", "r")
                .replace("Ｓ", "s")
                .replace("Ｔ", "t")
                .replace("Ｕ", "u")
                .replace("Ｖ", "v")
                .replace("Ｗ", "w")
                .replace("Ｘ", "x")
                .replace("Ｙ", "y")
                .replace("Ｚ", "z")
                .replace("ᴀ", "a")
                .replace("ʙ", "b")
                .replace("ᴄ", "c")
                .replace("ᴅ", "d")
                .replace("ᴇ", "e")
                .replace("ꜰ", "f")
                .replace("ɢ", "g")
                .replace("ʜ", "h")
                .replace("ɪ", "i")
                .replace("ᴊ", "j")
                .replace("ᴋ", "k")
                .replace("ʟ", "l")
                .replace("ᴍ", "m")
                .replace("ɴ", "n")
                .replace("ᴏ", "o")
                .replace("ᴘ", "p")
                .replace("ʀ", "r")
                .replace("ꜱ", "s")
                .replace("ᴛ", "t")
                .replace("ᴜ", "u")
                .replace("ᴠ", "v")
                .replace("ᴡ", "w")
                .replace("ʏ", "y")
                .replace("ᴢ", "z")
                .replace("ⓐ", "a")
                .replace("ⓑ", "b")
                .replace("ⓒ", "c")
                .replace("ⓓ", "d")
                .replace("ⓔ", "e")
                .replace("ⓕ", "f")
                .replace("ⓖ", "g")
                .replace("ⓗ", "h")
                .replace("ⓘ", "i")
                .replace("ⓙ", "j")
                .replace("ⓚ", "k")
                .replace("ⓛ", "l")
                .replace("ⓜ", "m")
                .replace("ⓝ", "n")
                .replace("ⓞ", "o")
                .replace("ⓟ", "p")
                .replace("ⓠ", "q")
                .replace("ⓡ", "r")
                .replace("ⓢ", "s")
                .replace("ⓣ", "t")
                .replace("ⓤ", "u")
                .replace("ⓥ", "v")
                .replace("ⓦ", "w")
                .replace("ⓧ", "x")
                .replace("ⓨ", "y")
                .replace("ⓩ", "z")
                .replace("Ⓐ", "a")
                .replace("Ⓑ", "b")
                .replace("Ⓒ", "c")
                .replace("Ⓓ", "d")
                .replace("Ⓔ", "e")
                .replace("Ⓕ", "f")
                .replace("Ⓖ", "g")
                .replace("Ⓗ", "h")
                .replace("Ⓘ", "i")
                .replace("Ⓙ", "j")
                .replace("Ⓚ", "k")
                .replace("Ⓛ", "l")
                .replace("Ⓜ", "m")
                .replace("Ⓝ", "n")
                .replace("Ⓞ", "o")
                .replace("Ⓟ", "p")
                .replace("Ⓠ", "q")
                .replace("Ⓡ", "r")
                .replace("Ⓢ", "s")
                .replace("Ⓣ", "t")
                .replace("Ⓤ", "u")
                .replace("Ⓥ", "v")
                .replace("Ⓦ", "w")
                .replace("Ⓧ", "x")
                .replace("Ⓨ", "y")
                .replace("Ⓩ", "z")
                .replace("？", "?")
                .replace("．", ".")
                .replace("［", "[")
                .replace("］", "]")
                .replace("｛", "{")
                .replace("｝", "}")
                .replace("＋", "+")
                .replace("＝", "=")
                .replace("！", "!")
                .replace("＠", "@")
                .replace("＃", "#")
                .replace("＄", "$")
                .replace("％", "%")
                .replace("＾", "^")
                .replace("＆", "&")
                .replace("＊", "*")
                .replace("－", "-")
                .replace("＿", "_")
                .replace("｜", "|")
                .replace("；", ";")
                .replace("：", ":")
                .replace("｀", "`")
                .replace("＇", "'")
                .replace("１", "1")
                .replace("２", "2")
                .replace("３", "3")
                .replace("４", "4")
                .replace("５", "5")
                .replace("６", "6")
                .replace("７", "7")
                .replace("８", "8")
                .replace("９", "9")
                .replace("０", "0")
                .replace("（", "(")
                .replace("）", ")")
                .replace("，", ",");
    }

    public static void tryRewarding(UUID uuid) {
        if (uuid == null) return;
        if (Config.REWARD_AMOUNT <= 0) return;
        if (!Bukkit.getPluginManager().isPluginEnabled("Vault")) return;
        if (!LuckPermsHook.hasPermission(uuid, "drchat.earnchatmoney")) return;
        if (!recentlyRewarded.add(uuid)) return;
        Bukkit.getScheduler().runTaskLater(DrChat.getInstance(), () -> recentlyRewarded.remove(uuid), Config.REWARD_INTERVAL);
        // Economy plugins expect to be used from the main thread
        Bukkit.getScheduler().runTask(DrChat.getInstance(), () -> VaultHook.giveMoney(uuid, Config.REWARD_AMOUNT));
    }

    public static void toggleFreeze() {
        isChatFrozen = !isChatFrozen;
    }

    public static boolean getFreezeStatus() {
        return isChatFrozen;
    }

    public static void sendFreezeStatus(CommandSender sender) {
        if (isChatFrozen) {
            send(sender, Lang.CHAT_IS_FROZEN);
        } else {
            send(sender, Lang.CHAT_IS_NOT_FROZEN);
        }
    }
}
