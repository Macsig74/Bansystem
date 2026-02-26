package fr.banplugin.managers;

import fr.banplugin.AdvancedBanSystem;
import fr.banplugin.models.Ban;
import fr.banplugin.models.IPBan;
import fr.banplugin.models.Mute;
import fr.banplugin.utils.TimeUtils;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class BanManager {

    private final AdvancedBanSystem plugin;

    // CACHES : Indispensables pour Folia
    private final Map<UUID, Ban> banCache = new ConcurrentHashMap<>();
    private final Map<UUID, Mute> muteCache = new ConcurrentHashMap<>();
    private final Map<String, IPBan> ipBanCache = new ConcurrentHashMap<>();

    public BanManager(AdvancedBanSystem plugin) {
        this.plugin = plugin;
    }

    /**
     * Initialise le cache au démarrage (Asynchrone)
     * Correction: Vérification de nullité pour éviter l'erreur Foreach
     */
    public void loadCache() {
        plugin.getServer().getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                List<Ban> activeBans = plugin.getDatabaseManager().getAllActiveBans();
                if (activeBans != null) {
                    activeBans.forEach(ban -> banCache.put(ban.getPlayerUuid(), ban));
                }

                List<Mute> activeMutes = plugin.getDatabaseManager().getAllActiveMutes();
                if (activeMutes != null) {
                    activeMutes.forEach(mute -> muteCache.put(mute.getPlayerUuid(), mute));
                }

                plugin.getLogger().info("✓ Cache chargé : " + banCache.size() + " bans, " + muteCache.size() + " mutes.");
            } catch (SQLException e) {
                plugin.getLogger().log(Level.SEVERE, "Impossible de charger le cache !", e);
            }
        });
    }

    // ==========================================
    // SECTION BANS
    // ==========================================

    /**
     * Correction: Ajout de la méthode manquante pour les GUI et stats
     */
    public CompletableFuture<List<Ban>> getAllActiveBans() {
        return CompletableFuture.completedFuture(new ArrayList<>(banCache.values()));
    }

    public CompletableFuture<Ban> checkBan(UUID playerUuid) {
        Ban cachedBan = banCache.get(playerUuid);
        if (cachedBan != null) {
            if (!cachedBan.isPermanent() && TimeUtils.isExpired(cachedBan.getExpirationTime())) {
                unbanPlayer(playerUuid);
                return CompletableFuture.completedFuture(null);
            }
            return CompletableFuture.completedFuture(cachedBan);
        }

        CompletableFuture<Ban> future = new CompletableFuture<>();
        plugin.getServer().getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                Ban ban = plugin.getDatabaseManager().getActiveBan(playerUuid);
                if (ban != null) {
                    if (!ban.isPermanent() && TimeUtils.isExpired(ban.getExpirationTime())) {
                        plugin.getDatabaseManager().removeBan(playerUuid);
                        future.complete(null);
                        return;
                    }
                    banCache.put(playerUuid, ban);
                }
                future.complete(ban);
            } catch (SQLException e) {
                future.complete(null);
            }
        });
        return future;
    }

    /**
     * Vérification IP pour Folia
     */
    public CompletableFuture<IPBan> checkIPBan(String ip) {
        CompletableFuture<IPBan> future = new CompletableFuture<>();
        plugin.getServer().getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                IPBan ipBan = plugin.getDatabaseManager().getActiveIPBan(ip);
                future.complete(ipBan);
            } catch (SQLException e) {
                future.complete(null);
            }
        });
        return future;
    }

    public CompletableFuture<Ban> banPlayer(UUID playerUuid, String playerName, UUID staffUuid,
                                            String staffName, String reason, long durationMillis) {
        CompletableFuture<Ban> future = new CompletableFuture<>();
        plugin.getServer().getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                plugin.getDatabaseManager().removeBan(playerUuid);
                long expirationTime = (durationMillis < 0) ? -1 : System.currentTimeMillis() + durationMillis;
                Ban ban = new Ban(playerUuid, playerName, staffUuid, staffName, reason, System.currentTimeMillis(), expirationTime);

                plugin.getDatabaseManager().addBan(ban);
                banCache.put(playerUuid, ban);

                Player player = Bukkit.getPlayer(playerUuid);
                if (player != null) {
                    player.getScheduler().run(plugin, (t) -> kickPlayer(player, ban), null);
                }
                future.complete(ban);
            } catch (SQLException e) {
                future.completeExceptionally(e);
            }
        });
        return future;
    }

    public CompletableFuture<List<Ban>> getBanHistory(UUID uuid) {
        CompletableFuture<List<Ban>> future = new CompletableFuture<>();
        plugin.getServer().getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                // Cette méthode doit exister dans DatabaseManager (voir message précédent)
                List<Ban> history = plugin.getDatabaseManager().getBanHistory(uuid);
                future.complete(history != null ? history : new ArrayList<>());
            } catch (SQLException e) {
                plugin.getLogger().log(Level.SEVERE, "Erreur historique SQL", e);
                future.complete(new ArrayList<>());
            }
        });
        return future;
    }

    public CompletableFuture<Boolean> unbanPlayer(UUID playerUuid) {
        banCache.remove(playerUuid);
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        plugin.getServer().getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                plugin.getDatabaseManager().removeBan(playerUuid);
                future.complete(true);
            } catch (SQLException e) {
                future.complete(false);
            }
        });
        return future;
    }

    // ==========================================
    // SECTION MUTES
    // ==========================================

    /**
     * Correction: Ajout de la méthode manquante pour le Listener de chat
     */
    public CompletableFuture<Mute> getActiveMute(UUID playerUuid) {
        Mute cached = muteCache.get(playerUuid);
        if (cached != null) {
            if (!cached.isPermanent() && TimeUtils.isExpired(cached.getExpirationTime())) {
                unmutePlayer(playerUuid);
                return CompletableFuture.completedFuture(null);
            }
            return CompletableFuture.completedFuture(cached);
        }

        CompletableFuture<Mute> future = new CompletableFuture<>();
        plugin.getServer().getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                Mute mute = plugin.getDatabaseManager().getActiveMute(playerUuid);
                if (mute != null) {
                    muteCache.put(playerUuid, mute);
                }
                future.complete(mute);
            } catch (SQLException e) {
                future.complete(null);
            }
        });
        return future;
    }

    public CompletableFuture<Mute> mutePlayer(UUID playerUuid, String playerName, UUID staffUuid,
                                              String staffName, String reason, long durationMillis) {
        CompletableFuture<Mute> future = new CompletableFuture<>();
        plugin.getServer().getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                plugin.getDatabaseManager().removeMute(playerUuid);
                long expirationTime = (durationMillis < 0) ? -1 : System.currentTimeMillis() + durationMillis;
                Mute mute = new Mute(playerUuid, playerName, staffUuid, staffName, reason, System.currentTimeMillis(), expirationTime);

                plugin.getDatabaseManager().addMute(mute);
                muteCache.put(playerUuid, mute);
                future.complete(mute);
            } catch (SQLException e) {
                future.completeExceptionally(e);
            }
        });
        return future;
    }

    public CompletableFuture<Boolean> unmutePlayer(UUID playerUuid) {
        muteCache.remove(playerUuid);
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        plugin.getServer().getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                plugin.getDatabaseManager().removeMute(playerUuid);
                future.complete(true);
            } catch (SQLException e) {
                future.complete(false);
            }
        });
        return future;
    }

    // ==========================================
    // UTILS & KICK
    // ==========================================

    public void kickPlayer(Player player, Ban ban) {
        String message = getKickMessage(ban);
        player.kick(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                .legacyAmpersand().deserialize(message));
    }

    public String getKickMessage(Ban ban) {
        String message = plugin.getConfigManager().getMessageRaw("ban-message");
        String staff = (ban.getStaffName() != null) ? ban.getStaffName() : "Console";
        long now = System.currentTimeMillis();

        String duration = ban.isPermanent() ? "Permanent" : TimeUtils.formatDuration(ban.getExpirationTime() - now);
        String expires = ban.isPermanent() ? "Jamais" : TimeUtils.formatDate(ban.getExpirationTime(), plugin.getConfigManager().getDateFormat());

        return message.replace("{staff}", staff)
                .replace("{reason}", ban.getReason())
                .replace("{duration}", duration)
                .replace("{expires}", expires);
    }

    public CompletableFuture<OfflinePlayer> resolvePlayer(String nameOrUuid) {
        try {
            UUID uuid = UUID.fromString(nameOrUuid);
            return CompletableFuture.completedFuture(Bukkit.getOfflinePlayer(uuid));
        } catch (IllegalArgumentException e) {
            CompletableFuture<OfflinePlayer> future = new CompletableFuture<>();
            plugin.getServer().getAsyncScheduler().runNow(plugin, (task) -> {
                future.complete(Bukkit.getOfflinePlayer(nameOrUuid));
            });
            return future;
        }
    }

    public Map<UUID, Ban> getBanCache() { return banCache; }
    public Map<UUID, Mute> getMuteCache() { return muteCache; }
}