package org.acornmc.drchat;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;


public class ChatListener implements Listener {

    @EventHandler(ignoreCancelled = true)
    public void onPlayerChat(AsyncChatEvent event) {
        Player player = event.getPlayer();

        // If the message was sent to staffchat, send it in staffchat
        if (Util.isStaffchatToggled(player.getUniqueId())) {
            Util.sendStaffchatMCToDiscord(player, event.originalMessage().toString());
            Util.sendStaffchatMCToMC(player, event.originalMessage().toString());
            event.setCancelled(true);
            return;
        }

        if (Util.getFreezeStatus() && !player.hasPermission("drchat.freeze.exempt")) {
            Util.send(player, Lang.CANT_TALK_NOW);
            event.setCancelled(true);
            Util.log(player.getName() + " tried to say " + event.originalMessage());
            return;
        }

        // If the player talked, we know they shouldn't be muted on Discord
        DiscordSRVHook.discordUnmute(player);

        // Remove spam
        String message = PlainTextComponentSerializer.plainText().serialize(event.originalMessage());
        String modifiedMessage = Util.filterMessage(message);

        // Handle swears in the message
        if (Util.containsSwears(message)) {
            Util.notifyCancelled(player.getName(), message);
            event.setCancelled(true);
            Util.punishForSwearing(event.getPlayer());
            return;
        }

        if (Util.isTooFrequent(player)) {
            event.setCancelled(true);
            Util.send(player, "&4Please don't spam");
            Util.punishFrequency(player);
            return;
        }

        // Either reward or notify modified
        if (modifiedMessage.equals(message)) {
            Util.tryRewarding(player.getUniqueId());
        } else {
            Util.notifyModified(player.getName(), message);
            event.message(Component.text(modifiedMessage));
        }
    }
}
