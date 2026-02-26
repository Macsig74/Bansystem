package fr.banplugin.listeners;

import fr.banplugin.AdvancedBanSystem;
import fr.banplugin.models.Ban;
import fr.banplugin.models.IPBan;
import fr.banplugin.utils.MessageUtils;
import fr.banplugin.utils.TimeUtils;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class PlayerConnectionListener implements Listener {

    private final AdvancedBanSystem plugin;

    public PlayerConnectionListener(AdvancedBanSystem plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerPreLogin(AsyncPlayerPreLoginEvent event) {
        try {
            // 1. Vérification du Ban par UUID
            // On utilise un timeout pour éviter de bloquer la connexion si la DB est figée
            Ban ban = plugin.getBanManager().checkBan(event.getUniqueId())
                    .get(5, TimeUnit.SECONDS);

            if (ban != null && ban.isActive()) {
                String kickMessage = plugin.getBanManager().getKickMessage(ban);
                event.disallow(
                        AsyncPlayerPreLoginEvent.Result.KICK_BANNED,
                        MessageUtils.toComponent(kickMessage)
                );
                return;
            }

            // 2. Vérification du Ban IP
            String ipAddress = event.getAddress().getHostAddress();
            IPBan ipBan = plugin.getDatabaseManager().getActiveIPBan(ipAddress);

            if (ipBan != null && ipBan.isActive()) {
                // Vérifier si le ban IP est expiré
                if (!ipBan.isPermanent() && TimeUtils.isExpired(ipBan.getExpirationTime())) {
                    // Suppression asynchrone (déjà sur un thread async ici)
                    plugin.getDatabaseManager().removeIPBan(ipAddress);
                } else {
                    // Le joueur est toujours banni IP
                    String kickMessage = getIPBanKickMessage(ipBan);
                    event.disallow(
                            AsyncPlayerPreLoginEvent.Result.KICK_BANNED,
                            MessageUtils.toComponent(kickMessage)
                    );
                }
            }
        } catch (InterruptedException | ExecutionException | TimeoutException e) {
            plugin.getLogger().severe("Erreur critique (Timeout/DB) lors de la vérification du ban pour " + event.getName());
        } catch (Exception e) {
            plugin.getLogger().severe("Erreur lors de la vérification du ban pour " + event.getName() + ": " + e.getMessage());
        }
    }

    private String getIPBanKickMessage(IPBan ipBan) {
        String message = plugin.getConfigManager().getMessageRaw("banip-message");

        String staffName = ipBan.getStaffName() != null ? ipBan.getStaffName() : "Console";
        long remaining = ipBan.getExpirationTime() - System.currentTimeMillis();

        String duration = ipBan.isPermanent() ? "Permanent" : TimeUtils.formatDuration(remaining);
        String expires = ipBan.isPermanent() ? "Jamais" :
                TimeUtils.formatDate(ipBan.getExpirationTime(),
                        plugin.getConfigManager().getDateFormat());

        return message.replace("{ip}", ipBan.getIpAddress())
                .replace("{staff}", staffName)
                .replace("{reason}", ipBan.getReason())
                .replace("{duration}", duration)
                .replace("{expires}", expires);
    }
}