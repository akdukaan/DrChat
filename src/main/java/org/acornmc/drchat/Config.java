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
    public static WordFilter WORD_FILTER;
    public static List<Pattern> SWEARS;
    public static String DISCORD_TO_MC_FORMAT;
    public static String MC_TO_MC_FORMAT;
    public static long MUTED_ROLE_ID;
    public static String SWEAR_PUNISHMENT;
    public static String SUSPECTED_SWEAR_PUNISHMENT;
    public static String FREQUENCY_PUNISHMENT;
    public static ConfigurationSection PREFIXES;
    public static String MESSAGE_SPLITTER;
    public static boolean HANDLE_DEATH_EVENTS;
    public static int REWARD_INTERVAL;
    public static double REWARD_AMOUNT;

    private static YamlConfiguration config;

    private static void init() {
        LANGUAGE_FILE = getString("language-file", "lang-en.yml");
        ENABLE_BSTATS = getBoolean("enable-bstats", true);
        loadSwears();
        DISCORD_TO_MC_FORMAT = getString("discord-to-mc-format", "&x&e&d&8&0&a&7&l[Staff] &f%nickname% &9> &f%message%");
        MC_TO_MC_FORMAT = getString("mc-to-mc-format", "&x&e&d&8&0&a&7&l[Staff] &f%name% &7> &f%message%");
        MUTED_ROLE_ID = getLong("mute-role-id", 0);
        SWEAR_PUNISHMENT = getString("command-punishment-for-swears", "ban %player% offensive language");
        SUSPECTED_SWEAR_PUNISHMENT = getString("command-punishment-for-suspected-swears", "");
        comment("command-punishment-for-suspected-swears", "For words pieced together from separate words or messages, which could be a coincidence.",
                "These are always blocked and shown to staff. Leave this empty to not punish anyone for them.");
        FREQUENCY_PUNISHMENT = getString("command-punishment-for-spam", "mute %player% 10m spam");
        PREFIXES = getYamlConfiguration("prefixes", new YamlConfiguration());
        MESSAGE_SPLITTER = getString("message-splitter", "> ");
        HANDLE_DEATH_EVENTS = getBoolean("handle-death-events", false);
        REWARD_INTERVAL = getInt("reward-interval", 300);
        REWARD_AMOUNT = getDouble("reward-amount", 0.00);
    }

    private static void loadSwears() {
        List<String> words = new ArrayList<>();
        SWEARS = new ArrayList<>();
        for (String swear : getStringList("swears", List.of("nigger", "nigga", "faggot", "卐"))) {
            // Anything with special characters is a regular expression
            if (swear.matches("[^\\\\^$.|?*+()\\[\\]{}]+")) {
                words.add(swear);
                if (swear.matches("[A-Za-z]{1,3}")) {
                    Bukkit.getLogger().warning("[DrChat] \"" + swear + "\" in swears is short, so it might block normal words that contain it.");
                }
                continue;
            }
            try {
                // DOTALL so that swears in multi-line Discord messages are caught
                SWEARS.add(Pattern.compile(swear, Pattern.DOTALL));
            } catch (PatternSyntaxException ex) {
                Bukkit.getLogger().log(Level.SEVERE, "Ignoring invalid regex in swears: " + swear, ex);
            }
        }
        WORD_FILTER = new WordFilter(words);
        comment("swears", "Words to block, even inside other words. Just type each word normally.",
                "Lookalike characters, stretched letters, and added letters, spaces, or punctuation are detected automatically.",
                "Regular expressions work too, but only catch exactly what they describe and have to match the whole message.");
    }

    private static void comment(String path, String... lines) {
        // Comments can't be put on a default, so save the option first
        if (!config.contains(path, true)) config.set(path, config.get(path));
        config.setComments(path, List.of(lines));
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
}
