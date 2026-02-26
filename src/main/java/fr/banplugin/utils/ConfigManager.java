package fr.banplugin.utils;

import fr.banplugin.AdvancedBanSystem;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.List;

public class ConfigManager {

    private final AdvancedBanSystem plugin;
    // Volatile garantit que les changements de cet objet sont visibles par tous les threads (Folia)
    private volatile FileConfiguration config;

    public ConfigManager(AdvancedBanSystem plugin) {
        this.plugin = plugin;
        load();
    }

    /**
     * Chargement initial. Sur Folia, appelé dans onEnable (Thread principal initial).
     */
    private synchronized void load() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        config = plugin.getConfig();
    }

    /**
     * Recharge la configuration de manière sécurisée pour les environnements multithread.
     */
    public synchronized void reload() {
        plugin.reloadConfig();
        config = plugin.getConfig();
    }

    // ========== DATABASE SETTINGS ==========

    public String getDatabaseType() {
        return config.getString("database.type", "sqlite");
    }

    public String getSqliteFile() {
        return config.getString("database.sqlite-file", "bans.db");
    }

    public String getMysqlHost() {
        return config.getString("database.mysql.host", "localhost");
    }

    public int getMysqlPort() {
        return config.getInt("database.mysql.port", 3306);
    }

    public String getMysqlDatabase() {
        return config.getString("database.mysql.database", "bansystem");
    }

    public String getMysqlUsername() {
        return config.getString("database.mysql.username", "root");
    }

    public String getMysqlPassword() {
        return config.getString("database.mysql.password", "password");
    }

    public boolean isMysqlSsl() {
        return config.getBoolean("database.mysql.ssl", false);
    }

    // ========== DISCORD SETTINGS ==========

    public boolean isDiscordEnabled() {
        return config.getBoolean("discord.enabled", false);
    }

    public String getDiscordToken() {
        return config.getString("discord.token", "");
    }

    public String getDiscordChannelId() {
        return config.getString("discord.channel-id", "");
    }

    public String getDiscordEmbedColor() {
        return config.getString("discord.embed-color", "#FF0000");
    }

    // ========== MESSAGES ==========

    /**
     * Récupère un message colorisé.
     * Note: MessageUtils.colorize doit être compatible Adventure/Component pour Folia.
     */
    public String getMessage(String key) {
        String msg = config.getString("messages." + key);
        if (msg == null) return "§cMessage manquant: " + key;
        return MessageUtils.colorize(getPrefix() + msg);
    }

    public String getMessageRaw(String key) {
        return config.getString("messages." + key, "");
    }

    public String getPrefix() {
        return MessageUtils.colorize(config.getString("messages.prefix", "&8[&cBanSystem&8] &r"));
    }

    // ========== AUTRES PARAMÈTRES ==========

    public List<String> getPresetDurations() {
        return config.getStringList("preset-durations");
    }

    public List<String> getPresetReasons() {
        return config.getStringList("preset-reasons");
    }

    public String getDateFormat() {
        return config.getString("settings.date-format", "dd/MM/yyyy HH:mm:ss");
    }

    public boolean isDebug() {
        return config.getBoolean("settings.debug", false);
    }
}