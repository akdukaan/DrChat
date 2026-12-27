package org.acornmc.drchat;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;

public class ChatListener implements Listener {

    // Don't move this to Paper's AsyncChatEvent. By default, DiscordSRV reads chat from AsyncPlayerChatEvent, which
    // fires first, so anything we block or change later would still reach Discord. Changes made here carry over to
    // AsyncChatEvent, so this also covers DiscordSRV's UseModernPaperChatEvent option.
    @SuppressWarnings("deprecation")
    @EventHandler(ignoreCancelled = true)
    public void onPlayerChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        String message = event.getMessage();

        // If the message was sent to staffchat, send it in staffchat
        if (Util.isStaffchatToggled(player.getUniqueId())) {
            if (player.hasPermission("drchat.staffchat")) {
                Util.sendStaffchat(player, message);
                event.setCancelled(true);
                return;
            }
            // They lost access since toggling it on
            Util.toggleStaffchat(player);
        }

        if (Util.getFreezeStatus() && !player.hasPermission("drchat.freeze.exempt")) {
            Util.send(player, Lang.CANT_TALK_NOW);
            event.setCancelled(true);
            Util.log(player.getName() + " tried to say " + message);
            return;
        }

        // If the player talked, we know they shouldn't be muted on Discord
        if (DrChat.isDiscordSRVHooked()) {
            DiscordSRVHook.discordUnmute(player);
        }

        // Handle swears in the message
        WordFilter.Match swear = Util.findSwear(player.getUniqueId(), message);
        if (swear != null) {
            Util.notifyCancelled(player.getName(), message, swear);
            event.setCancelled(true);
            Util.punishForSwearing(player, swear);
            return;
        }

        if (Util.isTooFrequent(player)) {
            event.setCancelled(true);
            Util.send(player, "&4Please don't spam");
            Util.punishFrequency(player);
            return;
        }

        // Remove spam, then either reward or notify modified
        String modifiedMessage = Util.filterMessage(message);
        if (modifiedMessage.equals(message)) {
            Util.tryRewarding(player.getUniqueId());
        } else {
            Util.notifyModified(player.getName());
            event.setMessage(modifiedMessage);
        }
    }
}
