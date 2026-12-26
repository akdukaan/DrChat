package org.acornmc.drchat;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.model.user.User;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.UUID;

public class LuckPermsHook {
    private static LuckPerms luckPerms = null;

    // Only call this if LuckPerms is enabled
    public static void connect(DrChat plugin) {
        luckPerms = Bukkit.getServicesManager().load(LuckPerms.class);
        if (luckPerms != null) {
            new LuckPermsListener(plugin, luckPerms).register();
        }
    }

    public static boolean hasPermission(UUID uuid, String permission) {
        if (luckPerms == null) {
            Player player = Bukkit.getPlayer(uuid);
            return player != null && player.hasPermission(permission);
        }
        User user = luckPerms.getUserManager().getUser(uuid);
        if (user == null) return false;
        return user.getCachedData().getPermissionData().checkPermission(permission).asBoolean();
    }
}
