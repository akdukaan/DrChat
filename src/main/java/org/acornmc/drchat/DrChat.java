package org.acornmc.drchat;

import github.scarsz.discordsrv.DiscordSRV;
import org.bstats.bukkit.Metrics;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class DrChat extends JavaPlugin {

    private static DrChat instance;
    // Object rather than DiscordSRVHook, since DiscordSRV might not be installed
    private static volatile Object discordSRVHook;

    @Override
    public void onEnable() {
        instance = this;
        Config.reload(this);
        Lang.reload(this);

        if (Config.ENABLE_BSTATS) {
            new Metrics(this, 8683);
        }

        Bukkit.getPluginManager().registerEvents(new ChatListener(), this);
        Bukkit.getPluginManager().registerEvents(new PlayerDeathListener(), this);

        PluginCommand drchatCommand = getCommand("drchat");
        if (drchatCommand != null) {
            drchatCommand.setExecutor(new CommandDrchat());
        }
        PluginCommand staffchatCommand = getCommand("staffchat");
        if (staffchatCommand != null) {
            staffchatCommand.setExecutor(new CommandStaffchat());
        }
        PluginCommand prefixCommand = getCommand("prefix");
        if (prefixCommand != null) {
            prefixCommand.setExecutor(new CommandPrefix());
        }

        if (isFound("DiscordSRV")) {
            DiscordSRVHook hook = new DiscordSRVHook();
            DiscordSRV.api.subscribe(hook);
            discordSRVHook = hook;
        }

        if (isFound("Essentials")) {
            Bukkit.getPluginManager().registerEvents(new LoginListener(), this);
            if (isDiscordSRVHooked()) {
                Bukkit.getPluginManager().registerEvents(new EssentialsHook(), this);
            }
        }

        if (isFound("LuckPerms")) {
            LuckPermsHook.connect(this);
        }
    }

    private static boolean isFound(String plugin) {
        boolean found = Bukkit.getPluginManager().isPluginEnabled(plugin);
        Util.log(plugin + (found ? " found!" : " not found!"));
        return found;
    }

    @Override
    public void onDisable() {
        if (isDiscordSRVHooked()) {
            DiscordSRV.api.unsubscribe(discordSRVHook);
            discordSRVHook = null;
        }
    }

    public static boolean isDiscordSRVHooked() {
        return discordSRVHook != null;
    }

    public static DrChat getInstance() {
        return instance;
    }
}
