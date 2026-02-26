package fr.banplugin;

import fr.banplugin.commands.*;
import fr.banplugin.database.DatabaseManager;
import fr.banplugin.discord.DiscordBot;
import fr.banplugin.listeners.MuteChatListener;
import fr.banplugin.listeners.PlayerConnectionListener;
import fr.banplugin.managers.BanManager;
import fr.banplugin.utils.ConfigManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Level;

public class AdvancedBanSystem extends JavaPlugin {

    private static AdvancedBanSystem instance;
    private ConfigManager configManager;
    private DatabaseManager databaseManager;
    private BanManager banManager;
    private DiscordBot discordBot;

    @Override
    public void onEnable() {
        instance = this;

        
        getLogger().info("   AdvancedBanSystem v" + getDescription().getVersion() + "activé");


        // 1. Chargement de la configuration
        try {
            configManager = new ConfigManager(this);
            getLogger().info("✓ Configuration chargée");
        } catch (Exception e) {
            getLogger().severe("✗ Erreur critique config: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // 2. Initialisation de la base de données (HikariCP recommandé pour Folia)
        try {
            databaseManager = new DatabaseManager(this);
            databaseManager.initialize();
            getLogger().info("✓ Base de données initialisée");
        } catch (Exception e) {
            getLogger().severe("✗ Erreur critique DB: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // 3. Initialisation du BanManager & Chargement du Cache
        banManager = new BanManager(this);
        banManager.loadCache(); // Cette méthode gère son propre asynchronisme (Folia-safe)
        getLogger().info("✓ Gestionnaire de bans et cache initialisés");

        // 4. Initialisation de Discord
        setupDiscord();

        // 5. Enregistrement des composants
        registerCommands();
        registerListeners();


    }

    @Override
    public void onDisable() {
        getLogger().info("Désactivation de AdvancedBanSystem...");

        // 1. ARRÊTER LES TÂCHES EN PREMIER (Crucial pour Folia)
        // Cela tue les boucles asynchrones qui tentent d'accéder à la DB
        getServer().getAsyncScheduler().cancelTasks(this);
        getServer().getGlobalRegionScheduler().cancelTasks(this);

        // 2. Déconnexion Discord propre
        if (discordBot != null) {
            try {
                discordBot.disconnect();
                getLogger().info("✓ Bot Discord déconnecté.");
            } catch (Exception e) {
                getLogger().warning("Erreur déconnexion Discord: " + e.getMessage());
            }
        }

        // 3. Fermeture de la DB (En dernier)
        // Le flag isShuttingDown dans ton DatabaseManager bloquera toute requête tardive
        if (databaseManager != null) {
            try {
                databaseManager.close();
                getLogger().info("✓ Connexions base de données fermées.");
            } catch (Exception e) {
                getLogger().warning("Erreur fermeture DB: " + e.getMessage());
            }
        }

        instance = null;
    }

    private void setupDiscord() {
        if (configManager.isDiscordEnabled()) {
            // Folia: On lance la connexion Discord de façon asynchrone
            getServer().getAsyncScheduler().runNow(this, (task) -> {
                try {
                    discordBot = new DiscordBot(this);
                    discordBot.connect();
                    getLogger().info("✓ Bot Discord connecté (Async)");
                } catch (Exception e) {
                    getLogger().log(Level.WARNING, "✗ Échec connexion Discord", e);
                }
            });
        }
    }

    private void registerCommands() {
        // Enregistrement classique (Folia gère les commandes via les threads de région)
        getCommand("ban").setExecutor(new BanCommand(this));
        getCommand("unban").setExecutor(new UnbanCommand(this));
        getCommand("banip").setExecutor(new BanIPCommand(this));
        getCommand("unbanip").setExecutor(new UnbanIPCommand(this));
        getCommand("kick").setExecutor(new KickCommand(this));
        getCommand("mute").setExecutor(new MuteCommand(this));
        getCommand("mutegui").setExecutor(new MuteGuiCommand(this));
        getCommand("unmute").setExecutor(new UnmuteCommand(this));
        getCommand("report").setExecutor(new ReportCommand(this));
        getCommand("reports").setExecutor(new ReportsGuiCommand(this));
        getCommand("baninfo").setExecutor(new BanInfoCommand(this));
        getCommand("bangui").setExecutor(new BanGuiCommand(this));
        getCommand("bansystem").setExecutor(new BanSystemCommand(this));
    }

    private void registerListeners() {
        getServer().getPluginManager().registerEvents(new PlayerConnectionListener(this), this);
        getServer().getPluginManager().registerEvents(new MuteChatListener(this), this);}



    public void reload() {
        // Reload de la config (Synchronized dans ConfigManager pour Folia)
        configManager.reload();

        // Rafraîchir le cache
        banManager.loadCache();

        // Gestion dynamique du bot Discord
        if (configManager.isDiscordEnabled() && discordBot == null) {
            setupDiscord();
        } else if (!configManager.isDiscordEnabled() && discordBot != null) {
            discordBot.disconnect();
            discordBot = null;
        }
    }

    public static AdvancedBanSystem getInstance() { return instance; }
    public ConfigManager getConfigManager() { return configManager; }
    public DatabaseManager getDatabaseManager() { return databaseManager; }
    public BanManager getBanManager() { return banManager; }
    public DiscordBot getDiscordBot() { return discordBot; }
}