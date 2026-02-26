package fr.banplugin.commands;

import fr.banplugin.AdvancedBanSystem;
import fr.banplugin.models.Ban;
import fr.banplugin.utils.MessageUtils;
import fr.banplugin.utils.TimeUtils;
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
import java.util.UUID;

public class BanCommand implements CommandExecutor, TabCompleter {

    private final AdvancedBanSystem plugin;

    public BanCommand(AdvancedBanSystem plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {

        if (!sender.hasPermission("bansystem.ban")) {
            sender.sendMessage(plugin.getConfigManager().getMessage("no-permission"));
            return true;
        }

        if (args.length < 3) {
            sender.sendMessage(plugin.getConfigManager().getMessage("usage-ban"));
            return true;
        }

        String targetName = args[0];
        String durationStr = args[1];
        String reason = String.join(" ", Arrays.copyOfRange(args, 2, args.length));

        // Parser la durée
        long duration = TimeUtils.parseDuration(durationStr);
        if (duration == 0) {
            sender.sendMessage(plugin.getConfigManager().getMessage("invalid-duration"));
            return true;
        }

        // Sur Folia, les appels de résolution (DB/Web) DOIVENT être asynchrones.
        // On suppose que resolvePlayer utilise déjà CompletableFuture.
        plugin.getBanManager().resolvePlayer(targetName).thenAccept(target -> {
            if (target == null || (!target.hasPlayedBefore() && !target.isOnline())) {
                sender.sendMessage(plugin.getConfigManager().getMessage("player-not-found"));
                return;
            }

            // Vérifier si déjà banni
            plugin.getBanManager().checkBan(target.getUniqueId()).thenAccept(existingBan -> {
                if (existingBan != null) {
                    sender.sendMessage(plugin.getConfigManager().getMessage("player-already-banned"));
                    return;
                }

                UUID staffUuid = sender instanceof Player ? ((Player) sender).getUniqueId() : null;
                String staffName = sender.getName();

                // Exécution du ban
                plugin.getBanManager().banPlayer(
                        target.getUniqueId(),
                        target.getName(),
                        staffUuid,
                        staffName,
                        reason,
                        duration
                ).thenAccept(ban -> {
                    if (ban == null) {
                        sender.sendMessage(plugin.getConfigManager().getMessage("error-occurred"));
                        return;
                    }

                    // Message de succès au sender
                    String successMsg = MessageUtils.replacePlaceholders(
                            plugin.getConfigManager().getMessage("ban-success"),
                            "player", target.getName()
                    );
                    sender.sendMessage(successMsg);

                    // Broadcast global (Folia gère le dispatching vers les régions)
                    String broadcastMsg = MessageUtils.replacePlaceholders(
                            plugin.getConfigManager().getMessage("ban-broadcast"),
                            "player", target.getName(),
                            "staff", staffName,
                            "reason", reason
                    );
                    Bukkit.broadcast(MessageUtils.toComponent(broadcastMsg), "bansystem.notify");

                    // Si le joueur est en ligne, on l'éjecte.
                    // Sur Folia, l'éjection doit se faire sur le thread de la région du joueur.
                    Player onlineTarget = Bukkit.getPlayer(target.getUniqueId());
                    if (onlineTarget != null) {
                        // Utilisation du EntityScheduler pour Folia
                        onlineTarget.getScheduler().run(plugin, (task) -> {
                            onlineTarget.kick(MessageUtils.toComponent(reason));
                        }, null);
                    }

                    // Notification Discord
                    if (plugin.getDiscordBot() != null) {
                        plugin.getDiscordBot().sendBanNotification(ban);
                    }
                });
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
            completions.addAll(plugin.getConfigManager().getPresetDurations());
        } else if (args.length == 3) {
            completions.addAll(plugin.getConfigManager().getPresetReasons());
        }

        return completions;
    }
}