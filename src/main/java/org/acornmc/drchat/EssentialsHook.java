package org.acornmc.drchat;

import com.earth2me.essentials.Essentials;
import com.earth2me.essentials.User;
import net.ess3.api.events.MuteStatusChangeEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.UUID;

// Syncs Essentials mutes to Discord. Only register this if both Essentials and DiscordSRV are enabled.
public class EssentialsHook implements Listener {

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void updateMuteStatus(MuteStatusChangeEvent event) {
        Player player = event.getAffected().getBase();
        if (event.getValue()) {
            DiscordSRVHook.discordMute(player);
            return;
        }
        DiscordSRVHook.discordUnmute(player);
    }

    public static Essentials getEssentials() {
        return (Essentials) Bukkit.getPluginManager().getPlugin("Essentials");
    }

    public static boolean isMuted(UUID uuid) {
        Essentials ess = getEssentials();
        if (ess == null) return false;
        User user = ess.getUser(uuid);
        return user != null && user.isMuted();
    }
}
