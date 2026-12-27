package org.acornmc.drchat;

import github.scarsz.discordsrv.DiscordSRV;
import github.scarsz.discordsrv.api.Subscribe;
import github.scarsz.discordsrv.api.events.DiscordGuildMessagePostProcessEvent;
import github.scarsz.discordsrv.dependencies.jda.api.entities.Guild;
import github.scarsz.discordsrv.dependencies.jda.api.entities.Member;
import github.scarsz.discordsrv.dependencies.jda.api.entities.Message;
import github.scarsz.discordsrv.dependencies.jda.api.entities.Role;
import github.scarsz.discordsrv.dependencies.jda.api.entities.TextChannel;
import github.scarsz.discordsrv.dependencies.jda.api.entities.User;
import github.scarsz.discordsrv.dependencies.kyori.adventure.text.Component;
import github.scarsz.discordsrv.dependencies.kyori.adventure.text.TextComponent;
import github.scarsz.discordsrv.dependencies.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import github.scarsz.discordsrv.objects.managers.AccountLinkManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.awt.Color;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Everything that touches DiscordSRV classes lives here. DiscordSRV is optional, so only call into
 * this class when {@link DrChat#isDiscordSRVHooked()} is true.
 * <p>
 * DiscordSRV ships its own relocated copy of Adventure. In this class, {@link Component} is that
 * copy, not the one Paper uses. Spigot doesn't have one, so don't use Paper's here.
 */
public class DiscordSRVHook {
    private static final String STAFF_CHANNEL = "staff-chat";
    // The separator in DiscordSRV's default DiscordToMinecraftChatMessageFormat
    private static final String DEFAULT_SPLITTER = " » ";
    private static boolean warnedAboutSplitter = false;

    public static void discordMute(OfflinePlayer player) {
        setMuteRole(player, true);
    }

    public static void discordUnmute(OfflinePlayer player) {
        setMuteRole(player, false);
    }

    private static void setMuteRole(OfflinePlayer player, boolean muted) {
        if (player == null || Config.MUTED_ROLE_ID == 0) return;
        // Looking up linked accounts can hit DiscordSRV's database, which it refuses to do on the main thread
        Bukkit.getScheduler().runTaskAsynchronously(DrChat.getInstance(), () -> {
            try {
                updateMuteRole(player, muted);
            } catch (RuntimeException ex) {
                // JDA throws if the bot is missing permissions or the role is above it
                Util.log("Could not update the Discord mute role for " + player.getName() + ": " + ex.getMessage());
            }
        });
    }

    static void updateMuteRole(OfflinePlayer player, boolean muted) {
        Guild guild = DiscordSRV.getPlugin().getMainGuild();
        if (guild == null) return;
        Role muteRole = guild.getRoleById(Config.MUTED_ROLE_ID);
        if (muteRole == null) return;
        String id = getMemberID(player);
        if (id == null) return;

        // Skip the API request if we already know the role is right. This runs on every chat message.
        Member member = guild.getMemberById(id);
        if (member != null && member.getRoles().contains(muteRole) == muted) return;

        if (muted) {
            guild.addRoleToMember(id, muteRole).queue();
        } else {
            guild.removeRoleFromMember(id, muteRole).queue();
        }
    }

    @Subscribe
    public void postProcess(DiscordGuildMessagePostProcessEvent event) {
        if (event.isCancelled()) return;

        // If it was sent in staffchat channel, send it in staffchat
        TextChannel staffchatChannel = DiscordSRV.getPlugin().getDestinationTextChannelForGameChannelName(STAFF_CHANNEL);
        if (staffchatChannel != null && event.getChannel().getId().equals(staffchatChannel.getId())) {
            event.setCancelled(true);
            sendStaffchatDiscordToMC(event.getAuthor(), event.getMember(), event.getMessage());
            return;
        }

        // If the player is muted or banned ingame, cancel the message and mute them on Discord
        User user = event.getAuthor();
        UUID uuid = uuidOf(user);
        if (!canUseDiscord(uuid)) {
            event.setCancelled(true);
            try {
                event.getMessage().delete().queue();
            } catch (RuntimeException ex) {
                Util.log("Could not delete a muted player's Discord message: " + ex.getMessage());
            }
            discordMute(Bukkit.getOfflinePlayer(uuid));
            return;
        }

        // Find where the author's message starts, so we never touch their name or the format
        String rawContent = event.getMessage().getContentRaw();
        String plain = PlainTextComponentSerializer.plainText().serialize(event.getMinecraftMessage());
        int bodyStart = findBodyStart(plain, event.getMessage().getContentDisplay(), Config.MESSAGE_SPLITTER);
        if (bodyStart == -1) {
            if (!warnedAboutSplitter) {
                warnedAboutSplitter = true;
                Util.log("Could not find where Discord messages start. Set message-splitter in DrChat's config.yml"
                        + " to the text right before %message% in DiscordSRV's messages.yml.");
            }
            bodyStart = 0;
        }
        String body = plain.substring(bodyStart);

        // DiscordSRV sends attachments and stickers as separate messages that are just a link.
        // Filtering those could only break the link.
        if (isAddonLink(body, rawContent)) return;

        // Handle swears in the message
        WordFilter.Match swear = Util.findSwear(rawContent);
        if (swear == null) swear = Util.findSwear(user.getId(), body);
        if (swear != null) {
            Util.notifyCancelled(usernameOf(user), body, swear);
            event.setCancelled(true);
            if (uuid != null) Util.punishForSwearing(Bukkit.getOfflinePlayer(uuid), swear);
            return;
        }

        // Remove spam and notify modified messages if bad
        String modifiedBody = Util.filterMessage(body);
        if (!modifiedBody.equals(body)) {
            Util.notifyModified(usernameOf(user));
            event.setMinecraftMessage(replaceBody(event.getMinecraftMessage(), bodyStart, modifiedBody));
            return;
        }

        // Reward
        Util.tryRewarding(uuid);
    }

    /**
     * Find where the author's message starts in a formatted message
     *
     * @param plain    The whole formatted message as plain text
     * @param content  What the author typed on Discord
     * @param splitter The configured text between the name and the message
     * @return The index the message starts at, or -1 if it can't be found
     */
    static int findBodyStart(String plain, String content, String splitter) {
        // Usually the message is passed along untouched at the end of the format
        if (!content.isBlank() && plain.endsWith(content)) {
            return plain.length() - content.length();
        }

        // Otherwise use whichever separator comes first, so one typed in the message can't hide what's before it
        int start = -1;
        int earliest = Integer.MAX_VALUE;
        for (String separator : new String[]{splitter, DEFAULT_SPLITTER}) {
            if (separator == null || separator.isEmpty()) continue;
            int index = plain.indexOf(separator);
            if (index != -1 && index < earliest) {
                earliest = index;
                start = index + separator.length();
            }
        }
        return start;
    }

    static boolean isAddonLink(String body, String rawContent) {
        return body.matches("https?://\\S+") && !rawContent.contains(body);
    }

    /**
     * Replace everything from an index onwards, keeping the formatting of what comes before it
     */
    static Component replaceBody(Component message, int start, String replacement) {
        return new BodyReplacer(start, replacement).apply(message);
    }

    private static class BodyReplacer {
        private final int start;
        private final String replacement;
        private int position = 0;
        private boolean replaced = false;

        BodyReplacer(int start, String replacement) {
            this.start = start;
            this.replacement = replacement;
        }

        Component apply(Component message) {
            Component result = visit(message);
            return replaced ? result : result.append(Component.text(replacement));
        }

        private Component visit(Component component) {
            if (component instanceof TextComponent) {
                TextComponent text = (TextComponent) component;
                String content = text.content();
                int end = position + content.length();
                if (end > start) {
                    String kept = content.substring(0, Math.max(0, start - position));
                    component = text.content(replaced ? kept : kept + replacement);
                    replaced = true;
                }
                position = end;
            }
            List<Component> children = new ArrayList<>();
            for (Component child : component.children()) {
                children.add(visit(child));
            }
            return component.children(children);
        }
    }

    private static void sendStaffchatDiscordToMC(User author, Member member, Message message) {
        // Webhooks have no member, and members don't always have roles
        List<Role> roles = member == null ? List.of() : member.getRoles();
        String topRole = roles.isEmpty() ? "" : roles.get(0).getName();
        Color color = roles.isEmpty() ? null : roles.get(0).getColor();
        String topRoleColor = color == null ? "&f" : String.format("&#%06x", color.getRGB() & 0xFFFFFF);

        String text = Util.formatStaffchat(
                Config.DISCORD_TO_MC_FORMAT.replace("%toprolecolor%", topRoleColor),
                withoutColors(message.getContentDisplay()),
                "%name%", withoutColors(author.getName()),
                "%nickname%", withoutColors(member == null ? author.getName() : member.getEffectiveName()),
                "%toprole%", withoutColors(topRole));
        Map<String, String> links = new LinkedHashMap<>();
        for (Message.Attachment attachment : message.getAttachments()) {
            String type = attachment.getContentType() == null ? "attachment" : attachment.getContentType();
            links.put(attachment.getUrl(), " <" + type + ">");
        }
        Util.broadcastWithLinks(text, links, "drchat.staffchat");
    }

    private static String withoutColors(String text) {
        return text.replace(String.valueOf(ChatColor.COLOR_CHAR), "");
    }

    public static void sendStaffchatMCToDiscord(Player player, String message) {
        if (!DiscordSRV.isReady) return;
        Bukkit.getScheduler().runTaskAsynchronously(DrChat.getInstance(), () ->
                DiscordSRV.getPlugin().processChatMessage(player, Util.colorize(message), STAFF_CHANNEL, false));
    }

    private static boolean canUseDiscord(UUID uuid) {
        // We can only check people who linked their accounts
        if (uuid == null) return true;
        if (Bukkit.getOfflinePlayer(uuid).isBanned()) return false;
        if (Bukkit.getPluginManager().isPluginEnabled("Essentials") && EssentialsHook.isMuted(uuid)) return false;
        return !Bukkit.getPluginManager().isPluginEnabled("LiteBans")
                || !(LitebansHook.isBanned(uuid) || LitebansHook.isMuted(uuid));
    }

    private static UUID uuidOf(User user) {
        AccountLinkManager alm = DiscordSRV.getPlugin().getAccountLinkManager();
        return alm == null ? null : alm.getUuid(user.getId());
    }

    private static String getMemberID(OfflinePlayer player) {
        AccountLinkManager alm = DiscordSRV.getPlugin().getAccountLinkManager();
        return alm == null ? null : alm.getDiscordId(player.getUniqueId());
    }

    private static String usernameOf(User user) {
        UUID uuid = uuidOf(user);
        String name = uuid == null ? null : Bukkit.getOfflinePlayer(uuid).getName();
        return name == null ? user.getName() + " (Discord)" : name;
    }
}
