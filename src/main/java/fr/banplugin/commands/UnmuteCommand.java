package fr.banplugin.commands;

import fr.banplugin.AdvancedBanSystem;
import fr.banplugin.utils.MessageUtils;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class UnmuteCommand implements CommandExecutor {

    private final AdvancedBanSystem plugin;

    public UnmuteCommand(AdvancedBanSystem plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("bansystem.unmute")) {
            sender.sendMessage(plugin.getConfigManager().getMessage("no-permission"));
            return true;
        }

        if (args.length < 1) {
            sender.sendMessage(plugin.getConfigManager().getMessage("usage-unmute"));
            return true;
        }

        String targetName = args[0];

        // Résolution du joueur (Async via CompletableFuture)
        plugin.getBanManager().resolvePlayer(targetName).thenAccept(target -> {
            if (target == null || (!target.hasPlayedBefore() && !target.isOnline())) {
                sendFeedback(sender, plugin.getConfigManager().getMessage("player-not-found"));
                return;
            }

            // Folia : Utilisation de l'AsyncScheduler pour les accès DB
            Bukkit.getAsyncScheduler().runNow(plugin, (scheduledTask) -> {
                try {
                    // Vérifier si le joueur est mute dans votre DB
                    var mute = plugin.getDatabaseManager().getActiveMute(target.getUniqueId());

                    // Note : On continue même si mute est null dans VOTRE plugin,
                    // pour s'assurer que l'unmute est bien envoyé aux autres plugins au cas où.

                    // Supprimer de la DB locale
                    if (mute != null) {
                        plugin.getDatabaseManager().removeMute(target.getUniqueId());
                    }

                    // Retour sur le GlobalRegionScheduler pour les commandes et feedbacks
                    Bukkit.getGlobalRegionScheduler().run(plugin, (task) -> {

                        // --- SYNCHRONISATION DES COMMANDES EXTERNES ---

                        // 1. Unmute Essentials
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "essentials:mute " + target.getName() + 0);

                        // 2. Unmute SVC
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "svcunmute " + target.getName());

                        // --- FEEDBACKS ---

                        String successMsg = MessageUtils.replacePlaceholders(
                                plugin.getConfigManager().getMessage("unmute-success"),
                                "player", target.getName()
                        );

                        // Envoi du message au staff
                        sender.sendMessage(successMsg);

                        // Notification Discord
                        if (plugin.getDiscordBot() != null) {
                            plugin.getDiscordBot().sendUnmuteNotification(target.getName(), sender.getName());
                        }
                    });

                } catch (Exception e) {
                    plugin.getLogger().severe("Erreur lors de l'unmute de " + target.getName() + ": " + e.getMessage());
                }
            });
        });

        return true;
    }

    /**
     * Envoie un message au CommandSender de manière sécurisée sur Folia.
     */
    private void sendFeedback(CommandSender sender, String message) {
        if (sender instanceof Player player) {
            player.getScheduler().run(plugin, (task) -> player.sendMessage(message), null);
        } else {
            Bukkit.getGlobalRegionScheduler().run(plugin, (task) -> sender.sendMessage(message));
        }
    }
}