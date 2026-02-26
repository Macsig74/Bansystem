package fr.banplugin.commands;

import fr.banplugin.AdvancedBanSystem;
import fr.banplugin.models.Mute;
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

public class MuteCommand implements CommandExecutor, TabCompleter {

    private final AdvancedBanSystem plugin;

    public MuteCommand(AdvancedBanSystem plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {

        if (!sender.hasPermission("bansystem.mute")) {
            sender.sendMessage(plugin.getConfigManager().getMessage("no-permission"));
            return true;
        }

        if (args.length < 3) {
            sender.sendMessage(plugin.getConfigManager().getMessage("usage-mute"));
            return true;
        }

        String targetName = args[0];
        String durationStr = args[1];
        String reason = String.join(" ", Arrays.copyOfRange(args, 2, args.length));

        long duration = TimeUtils.parseDuration(durationStr);
        if (duration == 0) {
            sender.sendMessage(plugin.getConfigManager().getMessage("invalid-duration"));
            return true;
        }

        // Utilisation de CompletableFuture (resolvePlayer)
        plugin.getBanManager().resolvePlayer(targetName).thenAccept(target -> {
            if (target == null || (!target.hasPlayedBefore() && !target.isOnline())) {
                sender.sendMessage(plugin.getConfigManager().getMessage("player-not-found"));
                return; // Ici le return vide est correct car c'est un Consumer (void)
            }

            UUID staffUuid = sender instanceof Player ? ((Player) sender).getUniqueId() : null;
            String staffName = sender.getName();
            long expirationTime = duration < 0 ? -1 : System.currentTimeMillis() + duration;

            Mute mute = new Mute(
                    target.getUniqueId(),
                    target.getName(),
                    staffUuid,
                    staffName,
                    reason,
                    System.currentTimeMillis(),
                    expirationTime
            );

            // Folia: AsyncScheduler pour la DB
            Bukkit.getAsyncScheduler().runNow(plugin, (scheduledTask) -> {
                try {
                    plugin.getDatabaseManager().addMute(mute);

                    // Folia: GlobalRegionScheduler pour les commandes et les messages
                    Bukkit.getGlobalRegionScheduler().run(plugin, (task) -> {

                        // 1. Commande personnalisée
                        String svcCommand = String.format("svcmute %s %s %s", target.getName(), durationStr, reason);
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), svcCommand);

                        // 2. Commande Essentials
                        String durationArg = mute.isPermanent() ? "" : durationStr;
                        String essentialsCommand = String.format("essentials:mute %s %s %s", target.getName(), durationArg, reason);
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), essentialsCommand);

                        // Notifications Staff
                        sender.sendMessage(MessageUtils.replacePlaceholders(
                                plugin.getConfigManager().getMessage("mute-success"),
                                "player", target.getName()
                        ));

                        String broadcastMsg = MessageUtils.replacePlaceholders(
                                plugin.getConfigManager().getMessage("mute-broadcast"),
                                "player", target.getName(),
                                "staff", staffName,
                                "reason", reason
                        );
                        Bukkit.broadcast(MessageUtils.toComponent(broadcastMsg), "bansystem.notify");

                        // Notification Joueur (EntityScheduler)
                        Player onlinePlayer = Bukkit.getPlayer(target.getUniqueId());
                        if (onlinePlayer != null) {
                            onlinePlayer.getScheduler().run(plugin, (playerTask) -> {
                                String muteMsg = MessageUtils.replacePlaceholders(
                                        plugin.getConfigManager().getMessageRaw("mute-message"),
                                        "staff", staffName,
                                        "reason", reason,
                                        "duration", mute.isPermanent() ? "Permanent" : TimeUtils.formatDuration(duration),
                                        "expires", mute.isPermanent() ? "Jamais" :
                                                TimeUtils.formatDate(expirationTime, plugin.getConfigManager().getDateFormat())
                                );
                                onlinePlayer.sendMessage(MessageUtils.colorize(muteMsg));
                            }, null);
                        }

                        if (plugin.getDiscordBot() != null) {
                            plugin.getDiscordBot().sendMuteNotification(mute);
                        }
                    });
                } catch (Exception e) {
                    plugin.getLogger().severe("Erreur lors du mute: " + e.getMessage());
                }
            });
        });

        return true; // Le return de onCommand doit être ici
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
            completions.addAll(Arrays.asList("Spam", "Insultes", "Flood", "Langage_inapproprié"));
        }

        return completions;
    }
}