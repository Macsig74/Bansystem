package fr.banplugin.commands;

import fr.banplugin.AdvancedBanSystem;
import fr.banplugin.utils.MessageUtils;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class UnbanCommand implements CommandExecutor {

    private final AdvancedBanSystem plugin;

    public UnbanCommand(AdvancedBanSystem plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("bansystem.unban")) {
            sender.sendMessage(plugin.getConfigManager().getMessage("no-permission"));
            return true;
        }

        if (args.length < 1) {
            sender.sendMessage(plugin.getConfigManager().getMessage("usage-unban"));
            return true;
        }

        String targetName = args[0];

        // La résolution du joueur est déjà asynchrone (CompletableFuture)
        plugin.getBanManager().resolvePlayer(targetName).thenAccept(target -> {
            if (target == null || (!target.hasPlayedBefore() && !target.isOnline())) {
                sender.sendMessage(plugin.getConfigManager().getMessage("player-not-found"));
                return;
            }

            // L'action de débannir est également asynchrone
            plugin.getBanManager().unbanPlayer(target.getUniqueId()).thenAccept(success -> {

                // On utilise le GlobalRegionScheduler ou le scheduler du joueur pour envoyer le message de succès
                if (sender instanceof Player player) {
                    player.getScheduler().run(plugin, (task) -> {
                        handleUnbanFeedback(player, success, target.getName());
                    }, null);
                } else {
                    // Pour la console, on peut utiliser le GlobalRegionScheduler
                    Bukkit.getGlobalRegionScheduler().run(plugin, (task) -> {
                        handleUnbanFeedback(sender, success, target.getName());
                    });
                }

                // Notification Discord (Asynchrone par nature dans ton bot)
                if (success && plugin.getDiscordBot() != null) {
                    plugin.getDiscordBot().sendUnbanNotification(target.getName(), sender.getName());
                }
            });
        });

        return true;
    }

    private void handleUnbanFeedback(CommandSender sender, boolean success, String targetName) {
        if (!success) {
            sender.sendMessage(plugin.getConfigManager().getMessage("unban-not-banned"));
            return;
        }

        String successMsg = MessageUtils.replacePlaceholders(
                plugin.getConfigManager().getMessage("unban-success"),
                "player", targetName
        );
        sender.sendMessage(successMsg);
    }
}