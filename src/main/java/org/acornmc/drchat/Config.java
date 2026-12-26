package org.acornmc.drchat;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

public class Config {
    public static String LANGUAGE_FILE;
    public static boolean ENABLE_BSTATS;
    public static List<Pattern> SWEARS;
    public static String DISCORD_TO_MC_FORMAT;
    public static String MC_TO_MC_FORMAT;
    public static long MUTED_ROLE_ID;
    public static String SWEAR_PUNISHMENT;
    public static String FREQUENCY_PUNISHMENT;
    public static ConfigurationSection PREFIXES;
    public static String MESSAGE_SPLITTER;
    public static boolean HANDLE_DEATH_EVENTS;
    public static int REWARD_INTERVAL;
    public static double REWARD_AMOUNT;
    public static List<String> COMMANDS_ON_RANKUP;
    public static List<String> COMMANDS_ON_RANKDOWN;
    public static List<String> RANKDOWN_TRIGGERS;
    public static List<String> RANKUP_TRIGGERS;

    private static YamlConfiguration config;

    private static void init() {
        LANGUAGE_FILE = getString("language-file", "lang-en.yml");
        ENABLE_BSTATS = getBoolean("enable-bstats", true);
        SWEARS = getPatternList("swears", List.of("(?i).*n[il1][gq9][gq9][3e]r.*","(?i).*n[il1][gq9][gq9][a4].*", "(?i).*f[4a][gq9][gq9][o0i1l][t7].*"));
        DISCORD_TO_MC_FORMAT = getString("discord-to-mc-format", "&x&e&d&8&0&a&7&l[Staff] &f%nickname% &9> &f%message%");
        MC_TO_MC_FORMAT = getString("mc-to-mc-format", "&x&e&d&8&0&a&7&l[Staff] &f%name% &7> &f%message%");
        MUTED_ROLE_ID = getLong("mute-role-id", 0);
        SWEAR_PUNISHMENT = getString("command-punishment-for-swears", "ban %player% offensive language");
        FREQUENCY_PUNISHMENT = getString("command-punishment-for-spam", "mute %player% 10m spam");
        PREFIXES = getYamlConfiguration("prefixes", new YamlConfiguration());
        MESSAGE_SPLITTER = getString("message-splitter", "> ");
        HANDLE_DEATH_EVENTS = getBoolean("handle-death-events", false);
        REWARD_INTERVAL = getInt("reward-interval", 300);
        REWARD_AMOUNT = getDouble("reward-amount", 0.00);
        COMMANDS_ON_RANKUP = getStringList("rankup.commands", List.of("lp user %player% meta removeprefix 1"));
        COMMANDS_ON_RANKDOWN = getStringList("rankdown.commands", List.of("lp user %player% meta removeprefix 1"));
        RANKDOWN_TRIGGERS = getStringList("rankdown.triggers", List.of("vip", "dragon"));
        RANKUP_TRIGGERS = getStringList("rankup.triggers", List.of("vip", "dragon"));
    }

    // ########################################################

    /**
     * Reload the configuration file
     */
    public static void reload(Plugin plugin) {
        File configFile = new File(plugin.getDataFolder(), "config.yml");
        config = new YamlConfiguration();
        try {
            config.load(configFile);
        } catch (IOException ignore) {
        } catch (InvalidConfigurationException ex) {
            Bukkit.getLogger().log(Level.SEVERE, "Could not load config.yml, please correct your syntax errors", ex);
            throw new RuntimeException(ex);
        }
        config.options().setHeader(List.of("This is the configuration file for " + plugin.getName()));
        config.options().copyDefaults(true);

        Config.init();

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

    private static boolean getBoolean(String path, boolean def) {
        config.addDefault(path, def);
        return config.getBoolean(path, config.getBoolean(path));
    }

    private static List<String> getStringList(String path, List<String> def) {
        config.addDefault(path, def);
        return config.getStringList(path);
    }

    private static int getInt(String path, int def) {
        config.addDefault(path, def);
        return config.getInt(path, config.getInt(path));
    }

    private static double getDouble(String path, double def) {
        config.addDefault(path, def);
        return config.getDouble(path, config.getDouble(path));
    }

    private static long getLong(String path, long def) {
        config.addDefault(path, def);
        return config.getLong(path, config.getLong(path));
    }

    private static ConfigurationSection getYamlConfiguration(String path, ConfigurationSection def) {
        config.addDefault(path, def);
        return config.getConfigurationSection(path);
    }

    private static List<Pattern> getPatternList(String path, List<String> def) {
        List<Pattern> patterns = new ArrayList<>();
        for (String regex : getStringList(path, def)) {
            try {
                // DOTALL so that swears in multi-line Discord messages are caught
                patterns.add(Pattern.compile(regex, Pattern.DOTALL));
            } catch (PatternSyntaxException ex) {
                Bukkit.getLogger().log(Level.SEVERE, "Ignoring invalid regex in " + path + ": " + regex, ex);
            }
        }
        return patterns;
    }
}
