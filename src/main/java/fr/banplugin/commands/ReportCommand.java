package fr.banplugin.commands;

import fr.banplugin.AdvancedBanSystem;
import fr.banplugin.models.Report;
import fr.banplugin.utils.MessageUtils;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ReportCommand implements CommandExecutor, TabCompleter {

    private final AdvancedBanSystem plugin;

    public ReportCommand(AdvancedBanSystem plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(MessageUtils.colorize("&cCette commande ne peut être exécutée que par un joueur."));
            return true;
        }

        if (!player.hasPermission("bansystem.report")) {
            player.sendMessage(plugin.getConfigManager().getMessage("no-permission"));
            return true;
        }

        if (args.length < 2) {
            player.sendMessage(plugin.getConfigManager().getMessage("usage-report"));
            return true;
        }

        String targetName = args[0];
        String reason = String.join(" ", Arrays.copyOfRange(args, 1, args.length));

        // Résolution asynchrone du joueur cible
        plugin.getBanManager().resolvePlayer(targetName).thenAccept(target -> {
            if (target == null || (!target.hasPlayedBefore() && !target.isOnline())) {
                player.sendMessage(plugin.getConfigManager().getMessage("player-not-found"));
                return;
            }

            if (target.getUniqueId().equals(player.getUniqueId())) {
                player.sendMessage(plugin.getConfigManager().getMessage("report-self"));
                return;
            }

            Report report = new Report(
                    player.getUniqueId(),
                    player.getName(),
                    target.getUniqueId(),
                    target.getName(),
                    reason,
                    System.currentTimeMillis()
            );

            // Folia : Utilisation de l'AsyncScheduler pour la base de données
            Bukkit.getAsyncScheduler().runNow(plugin, (scheduledTask) -> {
                try {
                    plugin.getDatabaseManager().addReport(report);

                    // Retour sur le GlobalRegionScheduler pour les notifications
                    Bukkit.getGlobalRegionScheduler().run(plugin, (task) -> {

                        // Message de succès au reporter (sur son scheduler de région)
                        player.getScheduler().run(plugin, (t) -> {
                            String successMsg = MessageUtils.replacePlaceholders(
                                    plugin.getConfigManager().getMessage("report-success"),
                                    "player", target.getName()
                            );
                            player.sendMessage(successMsg);
                        }, null);

                        // Notification aux staff en ligne
                        String broadcastMsg = MessageUtils.replacePlaceholders(
                                plugin.getConfigManager().getMessage("report-broadcast"),
                                "reporter", player.getName(),
                                "reported", target.getName(),
                                "reason", reason
                        );

                        String infoMsg = plugin.getConfigManager().getPrefix() + "&7Utilisez &e/reports &7pour voir tous les reports";

                        // Bukkit.getOnlinePlayers() est sûr pour l'itération,
                        // et sendMessage est thread-safe sur Folia.
                        for (Player staff : Bukkit.getOnlinePlayers()) {
                            if (staff.hasPermission("bansystem.reports")) {
                                staff.sendMessage(MessageUtils.colorize(broadcastMsg));
                                staff.sendMessage(MessageUtils.colorize(infoMsg));
                            }
                        }

                        // Notification Discord
                        if (plugin.getDiscordBot() != null) {
                            plugin.getDiscordBot().sendReportNotification(report);
                        }
                    });
                } catch (Exception e) {
                    plugin.getLogger().severe("Erreur lors de la création du report: " + e.getMessage());
                }
            });
        });

        return true;
    }

    @Nullable
    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        List<String> completions = new ArrayList<>();

        if (args.length == 1) {
            String search = args[0].toLowerCase();
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getName().toLowerCase().startsWith(search)) {
                    completions.add(player.getName());
                }
            }
        } else if (args.length == 2) {
            completions.addAll(List.of("Triche", "Insultes", "Spam", "Comportement_toxique"));
        }

        return completions;
    }
}