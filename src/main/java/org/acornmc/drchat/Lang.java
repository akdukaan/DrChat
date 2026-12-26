package org.acornmc.drchat;

import org.bukkit.Bukkit;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.logging.Level;

public class Lang {
    private static YamlConfiguration config;

    public static String COMMAND_NO_PERMISSION;
    public static String STAFFCHAT_TOGGLED_ON;
    public static String STAFFCHAT_TOGGLED_OFF;
    public static String CONFIG_RELOADED;
    public static String CHANGE_PREFIX_COLOR_SUCCESS;
    public static String CHANGE_PREFIX_COLOR_FAIL;
    public static String CHAT_IS_FROZEN;
    public static String CHAT_IS_NOT_FROZEN;
    public static String CANT_TALK_NOW;

    private static void init() {
        COMMAND_NO_PERMISSION = getString("command-no-permission", "&4You do not have permission for that command.");
        STAFFCHAT_TOGGLED_ON = getString("staffchat-toggled-on", "&aYou toggled on staffchat");
        STAFFCHAT_TOGGLED_OFF = getString("staffchat-toggled-off", "&aYou toggled off staffchat");
        CONFIG_RELOADED = getString("config-reloaded", "&aConfig reloaded!");
        CHANGE_PREFIX_COLOR_SUCCESS = getString("change-prefix-color-success", "&cYour prefix color has been changed");
        CHANGE_PREFIX_COLOR_FAIL = getString("change-prefix-color-fail", "&cInvalid prefix");
        CHAT_IS_FROZEN = getString("chat-is-frozen", "&aChat is now frozen");
        CHAT_IS_NOT_FROZEN = getString("chat-is-not-frozen", "&aChat is no longer frozen");
        CANT_TALK_NOW = getString("cant-talk-now", "&cYou can't talk right now");
    }

    // ########################################################

    /**
     * Reload the language file
     */
    public static void reload(Plugin plugin) {
        File configFile = new File(plugin.getDataFolder(), Config.LANGUAGE_FILE);
        config = new YamlConfiguration();
        try {
            config.load(configFile);
        } catch (IOException ignore) {
        } catch (InvalidConfigurationException ex) {
            Bukkit.getLogger().log(Level.SEVERE, "Could not load " + Config.LANGUAGE_FILE + ", please correct your syntax errors", ex);
            throw new RuntimeException(ex);
        }
        config.options().setHeader(List.of("This is the main language file for " + plugin.getName()));
        config.options().copyDefaults(true);

        Lang.init();

        try {
            config.save(configFile);
        } catch (IOException ex) {
            Bukkit.getLogger().log(Level.SEVERE, "Could not save " + configFile, ex);
        }
    }

    private static String getString(String path, String def) {
        config.addDefault(path, def);
        return config.getString(path, config.getString(path));
    }
}
