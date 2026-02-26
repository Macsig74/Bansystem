package fr.banplugin.commands;

import fr.banplugin.AdvancedBanSystem;
import fr.banplugin.utils.MessageUtils;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class UnbanIPCommand implements CommandExecutor {

    private final AdvancedBanSystem plugin;

    public UnbanIPCommand(AdvancedBanSystem plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("bansystem.unbanip")) {
            sender.sendMessage(plugin.getConfigManager().getMessage("no-permission"));
            return true;
        }

        if (args.length < 1) {
            sender.sendMessage(plugin.getConfigManager().getMessage("usage-unbanip"));
            return true;
        }

        String ipAddress = args[0];

        // Folia : Utilisation de l'AsyncScheduler pour les accès à la base de données
        Bukkit.getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                // Vérifier si l'IP est bannie (Bloquant DB)
                var ipBan = plugin.getDatabaseManager().getActiveIPBan(ipAddress);

                if (ipBan == null) {
                    sendFeedback(sender, plugin.getConfigManager().getMessage("unbanip-not-banned"));
                    return;
                }

                // Débannir l'IP (Bloquant DB)
                plugin.getDatabaseManager().removeIPBan(ipAddress);

                // Préparation du message de succès
                String successMsg = MessageUtils.replacePlaceholders(
                        plugin.getConfigManager().getMessage("unbanip-success"),
                        "ip", ipAddress
                );

                sendFeedback(sender, successMsg);

                // Notification Discord (Le bot gère généralement son propre asynchronisme)
                if (plugin.getDiscordBot() != null) {
                    plugin.getDiscordBot().sendIPUnbanNotification(ipAddress, sender.getName());
                }

            } catch (Exception e) {
                plugin.getLogger().severe("Erreur lors du déban IP pour " + ipAddress + ": " + e.getMessage());
            }
        });

        return true;
    }

    /**
     * Envoie un message au CommandSender de manière sécurisée sur Folia.
     */
    private void sendFeedback(CommandSender sender, String message) {
        if (sender instanceof Player player) {
            // Envoyer le message sur le thread de la région du joueur
            player.getScheduler().run(plugin, (task) -> player.sendMessage(message), null);
        } else {
            // Envoyer le message via le scheduler global pour la console
            Bukkit.getGlobalRegionScheduler().run(plugin, (task) -> sender.sendMessage(message));
        }
    }
}