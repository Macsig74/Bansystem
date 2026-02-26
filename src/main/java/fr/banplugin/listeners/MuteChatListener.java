package fr.banplugin.listeners;

import fr.banplugin.AdvancedBanSystem;
import fr.banplugin.models.Mute;
import fr.banplugin.utils.MessageUtils;
import fr.banplugin.utils.TimeUtils;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.inventory.AnvilInventory;

import java.util.concurrent.CompletableFuture;

public class MuteChatListener implements Listener {

    private final AdvancedBanSystem plugin;

    public MuteChatListener(AdvancedBanSystem plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerChat(AsyncChatEvent event) {
        // AsyncChatEvent est déjà asynchrone, on peut interroger la DB
        Player player = event.getPlayer();
        try {
            Mute mute = plugin.getDatabaseManager().getActiveMute(player.getUniqueId());
            if (mute != null && mute.isActive()) {
                if (!mute.isPermanent() && TimeUtils.isExpired(mute.getExpirationTime())) {
                    // Nettoyage asynchrone
                    plugin.getDatabaseManager().removeMute(player.getUniqueId());
                    return;
                }

                event.setCancelled(true);
                sendMuteActionBar(player, mute);
            }
        } catch (Exception e) {
            plugin.getLogger().severe("Erreur Mute Chat: " + e.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerCommand(PlayerCommandPreprocessEvent event) {
        String command = event.getMessage().toLowerCase();
        if (isChatCommand(command)) {
            /* * ATTENTION SUR FOLIA:
             * On ne peut pas interroger la DB de façon bloquante ici sans lagger la région.
             * L'idéal est d'utiliser un Cache synchronisé dans votre BanManager.
             * Si vous n'avez pas de cache, l'appel ci-dessous est risqué mais fonctionnel
             * car PlayerCommandPreprocessEvent n'est pas (encore) asynchrone.
             */
            checkMuteAndCancelSync(event.getPlayer(), () -> event.setCancelled(true));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAnvilOpen(InventoryOpenEvent event) {
        if (event.getInventory() instanceof AnvilInventory && event.getPlayer() instanceof Player player) {
            checkMuteAndCancelSync(player, () -> event.setCancelled(true));
        }
    }

    private boolean isChatCommand(String cmd) {
        return cmd.startsWith("/msg ") || cmd.startsWith("/message ") ||
                cmd.startsWith("/tell ") || cmd.startsWith("/w ") ||
                cmd.startsWith("/whisper ") || cmd.startsWith("/m ") ||
                cmd.startsWith("/reply ") || cmd.startsWith("/r ");
    }

    /**
     * Version "Sync" pour les événements de thread de région.
     * Note: Sur Folia, bloquer ici bloque la région entière.
     * Il est FORTEMENT conseillé de mettre en cache les mutes dans le BanManager.
     */
    private void checkMuteAndCancelSync(Player player, Runnable cancelAction) {
        try {
            // Requête SQL bloquante (impacte les TPS de la région sur Folia)
            Mute mute = plugin.getDatabaseManager().getActiveMute(player.getUniqueId());

            if (mute != null && mute.isActive()) {
                if (!mute.isPermanent() && TimeUtils.isExpired(mute.getExpirationTime())) {
                    // On délègue le retrait au scheduler Async pour ne pas bloquer davantage
                    Bukkit.getAsyncScheduler().runNow(plugin, (task) -> {
                        try { plugin.getDatabaseManager().removeMute(player.getUniqueId()); } catch (Exception ignored) {}
                    });
                    return;
                }

                cancelAction.run();
                sendMuteActionBar(player, mute);
            }
        } catch (Exception e) {
            plugin.getLogger().severe("Erreur vérification mute sync: " + e.getMessage());
        }
    }

    private void sendMuteActionBar(Player player, Mute mute) {
        // Folia: Les actions bars sont thread-safe, mais on utilise le scheduler de l'entité par sécurité
        player.getScheduler().run(plugin, (task) -> {
            String timeRemaining = mute.isPermanent() ? "Permanent" :
                    TimeUtils.formatDuration(TimeUtils.getTimeRemaining(mute.getExpirationTime()));

            String message = MessageUtils.colorize(
                    "&c&lMUTE &8| &7Durée: &e" + timeRemaining + " &8| &7Raison: &e" + mute.getReason()
            );

            player.sendActionBar(MessageUtils.toComponent(message));
        }, null);
    }
}