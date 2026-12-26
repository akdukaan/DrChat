package org.acornmc.drchat;

import com.earth2me.essentials.Essentials;
import com.earth2me.essentials.User;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

// Only register this if Essentials is enabled
public class LoginListener implements Listener {

    // Essentials updates the last account name after its own HIGHEST join listener, so we have to run before that
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!player.hasPermission("drchat.resetnickonrename")) return;
        Essentials ess = EssentialsHook.getEssentials();
        if (ess == null) return;
        User user = ess.getUser(player.getUniqueId());
        if (user == null) return;
        String lastName = user.getLastAccountName();
        if (lastName == null || lastName.equals(player.getName())) return;
        user.setNickname(player.getName());
    }
}
