package fr.banplugin.commands;

import fr.banplugin.AdvancedBanSystem;
import fr.banplugin.models.Ban;
import fr.banplugin.utils.MessageUtils;
import fr.banplugin.utils.TimeUtils;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public class BanInfoCommand implements CommandExecutor {

    private final AdvancedBanSystem plugin;

    public BanInfoCommand(AdvancedBanSystem plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("bansystem.info")) {
            sender.sendMessage(plugin.getConfigManager().getMessage("no-permission"));
            return true;
        }

        if (args.length < 1) {
            sender.sendMessage(MessageUtils.colorize(
                    plugin.getConfigManager().getPrefix() + "&cUsage: /baninfo <joueur>"));
            return true;
        }

        String targetName = args[0];

        // resolvePlayer doit être asynchrone (retourne un CompletableFuture)
        plugin.getBanManager().resolvePlayer(targetName).thenAccept(target -> {
            if (target == null || (!target.hasPlayedBefore() && !target.isOnline())) {
                sender.sendMessage(plugin.getConfigManager().getMessage("player-not-found"));
                return;
            }

            // Récupération de l'historique (Asynchrone via DB)
            plugin.getBanManager().getBanHistory(target.getUniqueId()).thenAccept(history -> {

                // Sur Folia, si on veut envoyer beaucoup de messages à la suite à un joueur,
                // il est parfois plus propre de le faire sur son propre scheduler de région
                // pour garantir l'ordre et la stabilité, bien que sendMessage soit thread-safe.

                if (sender instanceof Player player) {
                    player.getScheduler().run(plugin, (task) -> sendHistory(player, target.getName(), history), null);
                } else {
                    sendHistory(sender, target.getName(), history);
                }
            });
        });

        return true;
    }

    private void sendHistory(CommandSender sender, String targetName, List<Ban> history) {
        if (history.isEmpty()) {
            sender.sendMessage(MessageUtils.colorize(
                    plugin.getConfigManager().getPrefix() +
                            "&7Le joueur &e" + targetName + " &7n'a jamais été banni."));
            return;
        }

        sender.sendMessage(MessageUtils.colorize("&8&m------------------&r &c&lBAN INFO &8&m------------------"));
        sender.sendMessage(MessageUtils.colorize("&7Joueur: &e" + targetName));
        sender.sendMessage(MessageUtils.colorize("&7Nombre de bans: &e" + history.size()));
        sender.sendMessage("");

        // Afficher le ban actif s'il existe
        Ban activeBan = history.stream()
                .filter(Ban::isActive)
                .findFirst()
                .orElse(null);

        if (activeBan != null) {
            sender.sendMessage(MessageUtils.colorize("&c&lBAN ACTIF:"));
            displayBanInfo(sender, activeBan);
            sender.sendMessage("");
        }

        // Afficher l'historique
        if (history.size() > 1 || activeBan == null) {
            sender.sendMessage(MessageUtils.colorize("&e&lHISTORIQUE:"));
            int count = 0;
            for (Ban ban : history) {
                if (activeBan != null && ban.getId() == activeBan.getId()) continue;
                if (count >= 5) break;

                sender.sendMessage(MessageUtils.colorize("&8&l► &7Ban #" + ban.getId()));
                displayBanInfo(sender, ban);
                sender.sendMessage("");
                count++;
            }

            if (history.size() > 5) {
                sender.sendMessage(MessageUtils.colorize(
                        "&7... et &e" + (history.size() - 5) + " &7autre(s) ban(s)"));
            }
        }

        sender.sendMessage(MessageUtils.colorize("&8&m----------------------------------------"));
    }

    private void displayBanInfo(CommandSender sender, Ban ban) {
        String staff = ban.getStaffName() != null ? ban.getStaffName() : "Console";
        String banDate = TimeUtils.formatDate(ban.getBanTime(),
                plugin.getConfigManager().getDateFormat());

        String duration;
        if (ban.isPermanent()) {
            duration = "Permanent";
        } else {
            duration = TimeUtils.formatDuration(ban.getExpirationTime() - ban.getBanTime());
        }

        String expires = ban.isPermanent() ? "Jamais" :
                TimeUtils.formatDate(ban.getExpirationTime(),
                        plugin.getConfigManager().getDateFormat());
        String status = ban.isActive() ? "&aActif" : "&cInactif";

        sender.sendMessage(MessageUtils.colorize("  &7Staff: &e" + staff));
        sender.sendMessage(MessageUtils.colorize("  &7Raison: &e" + ban.getReason()));
        sender.sendMessage(MessageUtils.colorize("  &7Date: &e" + banDate));
        sender.sendMessage(MessageUtils.colorize("  &7Durée: &e" + duration));

        if (ban.isActive() && !ban.isPermanent()) {
            long remaining = TimeUtils.getTimeRemaining(ban.getExpirationTime());
            String remainingStr = TimeUtils.formatDuration(remaining);
            sender.sendMessage(MessageUtils.colorize("  &7Temps restant: &e" + remainingStr));
        }

        sender.sendMessage(MessageUtils.colorize("  &7Expire: &e" + expires));
        sender.sendMessage(MessageUtils.colorize("  &7Statut: " + status));
    }
}