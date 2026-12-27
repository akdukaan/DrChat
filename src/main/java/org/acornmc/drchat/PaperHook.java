package org.acornmc.drchat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.util.Map;

/**
 * Everything that uses Paper's Adventure API lives here. Spigot doesn't have it, so only call into this class when
 * {@link Util#HAS_ADVENTURE} is true.
 */
class PaperHook {

    /** Keeps the translations and hover text that the String version loses */
    static void sendDeathMessage(PlayerDeathEvent event, Player killer) {
        Component deathMessage = event.deathMessage();
        if (deathMessage == null) return;
        event.deathMessage(null);
        event.getEntity().sendMessage(deathMessage);
        if (killer != null) killer.sendMessage(deathMessage);
    }

    static void broadcastWithLinks(String text, Map<String, String> links, String permission) {
        Component component = LegacyComponentSerializer.legacySection().deserialize(text);
        for (Map.Entry<String, String> link : links.entrySet()) {
            component = component.append(Component.text(link.getValue()).clickEvent(ClickEvent.openUrl(link.getKey())));
        }
        Bukkit.broadcast(component, permission);
    }
}
