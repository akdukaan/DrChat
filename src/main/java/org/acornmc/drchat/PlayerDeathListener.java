package org.acornmc.drchat;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

// Used to make it so dying doesn't spam
public class PlayerDeathListener implements Listener {

    @SuppressWarnings("deprecation")
    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        if (!Config.HANDLE_DEATH_EVENTS) return;
        Player killed = event.getEntity();
        Player killer = killed.getKiller();
        if (killer != null && killer.getName().equals(killed.getName())) killer = null;

        if (Util.HAS_ADVENTURE) {
            PaperHook.sendDeathMessage(event, killer);
            return;
        }
        String deathMessage = event.getDeathMessage();
        if (deathMessage == null || deathMessage.isEmpty()) return;
        event.setDeathMessage(null);
        killed.sendMessage(deathMessage);
        if (killer != null) killer.sendMessage(deathMessage);
    }
}
