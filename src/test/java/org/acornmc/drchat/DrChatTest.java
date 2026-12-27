package org.acornmc.drchat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.File;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Runs the plugin with none of its optional dependencies enabled */
class DrChatTest {
    private ServerMock server;
    private DrChat plugin;
    private PlayerMock player;

    @BeforeEach
    void setUp() {
        System.setProperty("bstats.relocatecheck", "false");
        server = MockBukkit.mock();
        plugin = MockBukkit.load(DrChat.class);
        Config.SWEARS = List.of(Pattern.compile("(?i).*badword.*", Pattern.DOTALL));
        player = server.addPlayer("Steve");
        drain(player);
    }

    @AfterEach
    void tearDown() {
        if (Util.getFreezeStatus()) Util.toggleFreeze();
        MockBukkit.unmock();
    }

    @SuppressWarnings("deprecation")
    private AsyncPlayerChatEvent chat(String message) {
        AsyncPlayerChatEvent event = new AsyncPlayerChatEvent(false, player, message, new HashSet<>());
        new ChatListener().onPlayerChat(event);
        return event;
    }

    private static String drain(PlayerMock player) {
        StringBuilder all = new StringBuilder();
        Component next;
        while ((next = player.nextComponentMessage()) != null) {
            all.append(PlainTextComponentSerializer.plainText().serialize(next)).append('\n');
        }
        return all.toString();
    }

    @Test
    void enablesAndHandlesChatWithoutOptionalPlugins() {
        assertTrue(plugin.isEnabled());
        assertFalse(DrChat.isDiscordSRVHooked());
        Config.REWARD_AMOUNT = 1;
        AsyncPlayerChatEvent event = chat("hello there");
        assertFalse(event.isCancelled());
        assertEquals("hello there", event.getMessage());
        assertDoesNotThrow(() -> server.getPluginManager().disablePlugin(plugin));
    }

    @Test
    void filtersSpam() {
        assertEquals("aa hi", chat("aaaaa hi").getMessage());
        assertEquals("i am shouting very loudly", chat("I AM SHOUTING VERY LOUDLY").getMessage());
        assertEquals("1000000", chat("1000000").getMessage());
    }

    @Test
    void blocksSwearsIncludingDisguisedOnes() {
        assertTrue(chat("a badword here").isCancelled());
        assertTrue(chat("a ⓑⓐⓓⓦⓞⓡⓓ here").isCancelled());
        assertTrue(Util.findSwear("first line\nbadword\nlast line") != null);
    }

    @Test
    void operatorsAreNotified() {
        player.setOp(true);
        Util.notifyCancelled("Alex", "R&D", new WordFilter.Match("word", true));
        assertTrue(drain(player).contains("Original: R&D"));
    }

    @Test
    void limitsFrequency() {
        for (int i = 0; i < 5; i++) assertFalse(chat("message " + i).isCancelled());
        assertTrue(chat("one more").isCancelled());
        server.getScheduler().performTicks(101);
        assertFalse(chat("later").isCancelled());
    }

    @Test
    void commandsAndFreeze() {
        player.setOp(true);
        assertDoesNotThrow(() -> server.dispatchCommand(player, "drchat"));
        server.dispatchCommand(player, "drchat freeze");
        assertTrue(Util.getFreezeStatus());
        assertFalse(chat("exempt").isCancelled());
        player.setOp(false);
        assertTrue(chat("frozen").isCancelled());
    }

    @Test
    void staffchat() {
        player.setOp(true);
        PlayerMock other = server.addPlayer("Alex");
        server.dispatchCommand(player, "staffchat");
        drain(player);
        assertTrue(chat("secret %name%").isCancelled());
        assertEquals("[Staff] Steve > secret %name%\n", drain(player));
        assertEquals("", drain(other));

        // Losing access takes you out of staffchat
        player.setOp(false);
        assertFalse(chat("public").isCancelled());
    }

    @Test
    void parsesColors() {
        Util.send(player, "&#ed80a7hex &x&e&d&8&0&a&7legacy &lbold R&D &z");
        assertEquals("hex legacy bold R &z\n", drain(player));
        assertEquals("\u00A7x\u00A7e\u00A7d\u00A78\u00A70\u00A7a\u00A77", Util.colorize("&#ed80a7"));
    }

    @Test
    void staffchatColorsDoNotLeak() {
        assertEquals("\u00A7x\u00A7e\u00A7d\u00A78\u00A70\u00A7a\u00A77\u00A7lAlex \u00A7chi\u00A7r\u00A7x\u00A7e\u00A7d\u00A78\u00A70\u00A7a\u00A77\u00A7l! %other% $1",
                Util.formatStaffchat("&#ed80a7&l%name% %message%! %other% $1", Util.colorize("&chi"), "%name%", "Alex"));
        // Placeholders and color codes in what gets inserted are left alone
        assertEquals("&c%message%: %name% $1", Util.formatStaffchat("%name%: %message%", "%name% $1", "%name%", "&c%message%"));
    }

    @Test
    void deathMessagesOnlyGoToThoseInvolved() {
        PlayerMock other = server.addPlayer("Alex");
        drain(player);
        drain(other);
        Config.HANDLE_DEATH_EVENTS = true;
        player.setHealth(0);
        assertNotEquals("", drain(player));
        assertEquals("", drain(other));
    }

    @Test
    void reloadRestoresRemovedOptions() throws Exception {
        File file = new File(plugin.getDataFolder(), "config.yml");
        Files.writeString(file.toPath(), "message-splitter: '# '\nprefixes:\n  old:\n    regex: a\nswears: ['[', 'ok.*']\n");
        Config.reload(plugin);
        assertEquals("# ", Config.MESSAGE_SPLITTER);
        assertEquals(1, Config.SWEARS.size());
        assertTrue(Config.PREFIXES.contains("old"));

        Files.writeString(file.toPath(), "");
        Config.reload(plugin);
        assertEquals("> ", Config.MESSAGE_SPLITTER);
        assertFalse(Config.PREFIXES.contains("old"));
    }

    @Test
    void blocksWordsSplitBetweenMessages() {
        Config.WORD_FILTER = new WordFilter(List.of("badword"));
        Config.SWEARS = List.of();
        assertFalse(chat("bad").isCancelled());
        assertTrue(chat("word").isCancelled());
        // Blocked messages don't count towards later ones
        assertFalse(chat("hello").isCancelled());
    }

    @Test
    void wordListsLoadFromTheConfig() throws Exception {
        File file = new File(plugin.getDataFolder(), "config.yml");
        Files.writeString(file.toPath(), "swears: [badword, '.*old regex.*']\n");
        Config.reload(plugin);
        assertNotNull(Util.findSwear("b4dw0rd"));
        assertNotNull(Util.findSwear("an old regex"));
        assertNull(Util.findSwear("a normal message"));
        String saved = Files.readString(file.toPath());
        assertTrue(saved.contains("# Words to block, even inside other words"), saved);
        assertTrue(saved.contains("old regex"), saved);
        // Saving again doesn't change anything
        Config.reload(plugin);
        assertEquals(saved, Files.readString(file.toPath()));
    }
}
