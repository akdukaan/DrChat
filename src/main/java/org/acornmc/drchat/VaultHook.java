package org.acornmc.drchat;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.UUID;

// Only call this if Vault is enabled
public class VaultHook {

    public static void giveMoney(UUID uuid, double amount) {
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (rsp == null) return;
        rsp.getProvider().depositPlayer(Bukkit.getOfflinePlayer(uuid), amount);
    }
}
