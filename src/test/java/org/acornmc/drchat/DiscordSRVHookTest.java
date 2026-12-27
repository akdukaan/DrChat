package org.acornmc.drchat;

import github.scarsz.discordsrv.DiscordSRV;
import github.scarsz.discordsrv.api.events.DiscordGuildMessagePostProcessEvent;
import github.scarsz.discordsrv.dependencies.jda.api.entities.*;
import github.scarsz.discordsrv.dependencies.jda.api.events.message.guild.GuildMessageReceivedEvent;
import github.scarsz.discordsrv.dependencies.jda.api.requests.restaction.AuditableRestAction;
import github.scarsz.discordsrv.dependencies.kyori.adventure.text.Component;
import github.scarsz.discordsrv.dependencies.kyori.adventure.text.minimessage.MiniMessage;
import github.scarsz.discordsrv.dependencies.kyori.adventure.text.minimessage.tag.Tag;
import github.scarsz.discordsrv.dependencies.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import github.scarsz.discordsrv.dependencies.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import github.scarsz.discordsrv.objects.managers.AccountLinkManager;
import github.scarsz.discordsrv.util.MessageUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DiscordSRVHookTest {
    private ServerMock server;
    private MockedStatic<DiscordSRV> discordSRVStatic;
    private DiscordSRV discordSRV;
    private AccountLinkManager links;
    private Guild guild;
    private Message message;
    private Member member;
    private TextChannel channel;
    private GuildMessageReceivedEvent jdaEvent;

    @BeforeEach
    void setUp() {
        System.setProperty("bstats.relocatecheck", "false");
        server = MockBukkit.mock();
        MockBukkit.load(DrChat.class);
        Config.SWEARS = List.of(Pattern.compile("(?i).*badword.*", Pattern.DOTALL));

        discordSRV = mock(DiscordSRV.class);
        links = mock(AccountLinkManager.class);
        guild = mock(Guild.class);
        when(discordSRV.getAccountLinkManager()).thenReturn(links);
        when(discordSRV.getMainGuild()).thenReturn(guild);
        discordSRVStatic = mockStatic(DiscordSRV.class);
        discordSRVStatic.when(DiscordSRV::getPlugin).thenReturn(discordSRV);

        User user = mock(User.class);
        when(user.getId()).thenReturn("42");
        when(user.getName()).thenReturn("alex");
        message = mock(Message.class);
        member = mock(Member.class);
        when(member.getEffectiveName()).thenReturn("Alex");
        channel = mock(TextChannel.class);
        when(channel.getId()).thenReturn("7");
        jdaEvent = mock(GuildMessageReceivedEvent.class);
        when(jdaEvent.getAuthor()).thenReturn(user);
        when(jdaEvent.getMember()).thenReturn(member);
        when(jdaEvent.getMessage()).thenReturn(message);
        when(jdaEvent.getChannel()).thenReturn(channel);
    }

    @AfterEach
    void tearDown() {
        discordSRVStatic.close();
        MockBukkit.unmock();
    }

    /** Formats like DiscordSRV does with its default DiscordToMinecraftChatMessageFormat */
    private static Component format(String name, String body) {
        return MiniMessage.miniMessage().deserialize("[<aqua>Discord</aqua>] " + name + " » <message>",
                TagResolver.builder().tag("message", Tag.inserting(MessageUtil.plainTextToComponent(body))).build());
    }

    private DiscordGuildMessagePostProcessEvent send(String typed, String name, String body) {
        when(message.getContentRaw()).thenReturn(typed);
        when(message.getContentDisplay()).thenReturn(typed);
        DiscordGuildMessagePostProcessEvent event =
                new DiscordGuildMessagePostProcessEvent(jdaEvent, false, format(name, body));
        new DiscordSRVHook().postProcess(event);
        return event;
    }

    private static String plain(DiscordGuildMessagePostProcessEvent event) {
        return PlainTextComponentSerializer.plainText().serialize(event.getMinecraftMessage());
    }

    @Test
    void leavesNormalMessagesAlone() {
        assertEquals(format("Alex", "hi"), send("hi", "Alex", "hi").getMinecraftMessage());
    }

    @Test
    void onlyFiltersTheMessage() {
        String caps = "I AM SHOUTING VERY LOUDLY";
        DiscordGuildMessagePostProcessEvent event = send(caps, "XxALEXXXXXXxX", caps);
        assertEquals("[Discord] XxALEXXXXXXxX » i am shouting very loudly", plain(event));
        // The format keeps its colors
        assertTrue(MessageUtil.toLegacy(event.getMinecraftMessage()).contains("\u00A7bDiscord"));
    }

    @Test
    void filtersMessagesDiscordSRVReformatted() {
        assertEquals("[Discord] Alex » aa > https://a.b c",
                plain(send("**aaaaaaaa** > https://a.b c", "Alex", "aaaaaaaa > https://a.b c")));
    }

    @Test
    void blocksSwears() {
        assertTrue(send("badword", "Alex", "badword").isCancelled());
        assertTrue(send("line\nbadword", "Alex", "line\nbadword").isCancelled());
        // A separator in the message used to hide everything before it
        assertTrue(send("**badword** > hi", "Alex", "badword > hi").isCancelled());
        // Someone's name isn't their message
        assertFalse(send("hi", "badword", "hi").isCancelled());
    }

    @Test
    void doesNotBreakAttachmentLinks() {
        String url = "https://cdn.discordapp.com/ABCDEFGHIJKLMNOPQRSTUVWXYZ.png";
        assertEquals("[Discord] Alex » " + url, plain(send("look", "Alex", url)));
    }

    @Test
    void stopsBannedPlayers() {
        PlayerMock player = server.addPlayer("Steve");
        when(links.getUuid("42")).thenReturn(player.getUniqueId());
        AuditableRestAction<Void> delete = mock();
        when(message.delete()).thenReturn(delete);
        player.ban(null, (java.util.Date) null, null, false);

        assertTrue(send("badword", "Alex", "badword").isCancelled());
        verify(delete).queue();
    }

    @Test
    void staffchatWorksWithoutRolesOrMember() {
        PlayerMock staff = server.addPlayer("Steve");
        staff.setOp(true);
        while (staff.nextComponentMessage() != null) ;
        when(discordSRV.getDestinationTextChannelForGameChannelName("staff-chat")).thenReturn(channel);
        when(member.getRoles()).thenReturn(List.of());
        when(message.getAttachments()).thenReturn(List.of());

        assertTrue(send("R&D %name%", "Alex", "x").isCancelled());
        assertEquals("[Staff] Alex > R&D %name%", nextMessage(staff));

        when(jdaEvent.getMember()).thenReturn(null);
        send("from a webhook", "Alex", "x");
        assertEquals("[Staff] alex > from a webhook", nextMessage(staff));
    }

    @Test
    void staffchatShowsAttachments() {
        PlayerMock staff = server.addPlayer("Steve");
        staff.setOp(true);
        while (staff.nextComponentMessage() != null) ;
        when(discordSRV.getDestinationTextChannelForGameChannelName("staff-chat")).thenReturn(channel);
        when(member.getRoles()).thenReturn(List.of());
        Message.Attachment attachment = mock(Message.Attachment.class);
        when(attachment.getContentType()).thenReturn("image/png");
        when(attachment.getUrl()).thenReturn("https://example.com/a.png");
        when(message.getAttachments()).thenReturn(List.of(attachment));

        assertTrue(send("look", "Alex", "x").isCancelled());
        var sent = staff.nextComponentMessage();
        assertEquals("[Staff] Alex > look <image/png>", net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(sent));
        assertTrue(sent.toString().contains("https://example.com/a.png"), sent.toString());
    }

    private static String nextMessage(PlayerMock player) {
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                .serialize(player.nextComponentMessage());
    }

    @Test
    void onlyUpdatesMuteRoleWhenNeeded() {
        PlayerMock player = server.addPlayer("Steve");
        Config.MUTED_ROLE_ID = 9;
        Role role = mock(Role.class);
        AuditableRestAction<Void> action = mock();
        when(guild.getRoleById(9L)).thenReturn(role);
        when(links.getDiscordId(player.getUniqueId())).thenReturn("42");
        when(guild.getMemberById("42")).thenReturn(member);
        when(guild.removeRoleFromMember("42", role)).thenReturn(action);

        when(member.getRoles()).thenReturn(List.of());
        DiscordSRVHook.updateMuteRole(player, false);
        verify(action, never()).queue();

        when(member.getRoles()).thenReturn(List.of(role));
        DiscordSRVHook.updateMuteRole(player, false);
        verify(action).queue();
    }

    @Test
    void survivesDiscordSRVNotBeingConnected() {
        when(discordSRV.getMainGuild()).thenReturn(null);
        Config.MUTED_ROLE_ID = 9;
        PlayerMock player = server.addPlayer("Steve");
        assertDoesNotThrow(() -> DiscordSRVHook.updateMuteRole(player, true));
    }
}
