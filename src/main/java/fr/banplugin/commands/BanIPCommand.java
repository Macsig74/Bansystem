package fr.banplugin.commands;

import fr.banplugin.AdvancedBanSystem;
import fr.banplugin.models.IPBan;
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

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

public class BanIPCommand implements CommandExecutor, TabCompleter {

    private final AdvancedBanSystem plugin;
    private static final Pattern IP_PATTERN = Pattern.compile(
            "^((25[0-5]|(2[0-4]|1\\d|[1-9]|)\\d)\\.?\\b){4}$"
    );

    public BanIPCommand(AdvancedBanSystem plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("bansystem.banip")) {
            sender.sendMessage(plugin.getConfigManager().getMessage("no-permission"));
            return true;
        }

        if (args.length < 3) {
            sender.sendMessage(plugin.getConfigManager().getMessage("usage-banip"));
            return true;
        }

        String target = args[0];
        String durationStr = args[1];
        String reason = String.join(" ", Arrays.copyOfRange(args, 2, args.length));

        long duration = TimeUtils.parseDuration(durationStr);
        if (duration == 0) {
            sender.sendMessage(plugin.getConfigManager().getMessage("invalid-duration"));
            return true;
        }

        if (IP_PATTERN.matcher(target).matches()) {
            banIP(sender, target, duration, reason);
        } else {
            Player player = Bukkit.getPlayer(target);
            if (player != null && player.isOnline()) {
                InetSocketAddress address = player.getAddress();
                if (address == null) {
                    sender.sendMessage(MessageUtils.colorize(
                            plugin.getConfigManager().getPrefix() + "&cImpossible de récupérer l'IP du joueur."));
                    return true;
                }
                String ipAddress = address.getAddress().getHostAddress();
                banIP(sender, ipAddress, duration, reason);
            } else {
                sender.sendMessage(MessageUtils.colorize(
                        plugin.getConfigManager().getPrefix() + "&eRecherche de l'IP (Asynchrone)..."));

                plugin.getBanManager().resolvePlayer(target).thenAccept(offlinePlayer -> {
                    if (offlinePlayer == null || (!offlinePlayer.hasPlayedBefore() && !offlinePlayer.isOnline())) {
                        sender.sendMessage(plugin.getConfigManager().getMessage("player-not-found"));
                        return;
                    }

                    // Note : Pour un vrai système offline, il faudrait récupérer l'IP en DB ici.
                    sender.sendMessage(MessageUtils.colorize(
                            plugin.getConfigManager().getPrefix() + "&cLa recherche d'IP offline doit être implémentée via votre DatabaseManager."));
                });
            }
        }
        return true;
    }

    private void banIP(CommandSender sender, String ipAddress, long duration, String reason) {
        UUID staffUuid = sender instanceof Player ? ((Player) sender).getUniqueId() : null;
        String staffName = sender.getName();
        long expirationTime = duration < 0 ? -1 : System.currentTimeMillis() + duration;

        IPBan ipBan = new IPBan(ipAddress, staffUuid, staffName, reason,
                System.currentTimeMillis(), expirationTime);

        // Utilisation de l'AsyncScheduler de Folia pour la base de données
        Bukkit.getAsyncScheduler().runNow(plugin, (scheduledTask) -> {
            try {
                plugin.getDatabaseManager().addIPBan(ipBan);

                // Retour sur un thread synchrone global pour les messages et le broadcast
                Bukkit.getGlobalRegionScheduler().run(plugin, (task) -> {
                    String successMsg = MessageUtils.replacePlaceholders(
                            plugin.getConfigManager().getMessage("banip-success"),
                            "ip", ipAddress
                    );
                    sender.sendMessage(successMsg);

                    String broadcastMsg = MessageUtils.replacePlaceholders(
                            plugin.getConfigManager().getMessage("banip-broadcast"),
                            "ip", ipAddress,
                            "staff", staffName,
                            "reason", reason
                    );
                    Bukkit.broadcast(MessageUtils.toComponent(broadcastMsg), "bansystem.notify");

                    // Kick les joueurs (chaque joueur sur sa région)
                    kickPlayersWithIP(ipAddress, ipBan);

                    if (plugin.getDiscordBot() != null) {
                        plugin.getDiscordBot().sendIPBanNotification(ipBan);
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().severe("Erreur lors du ban IP: " + e.getMessage());
            }
        });
    }

    private void kickPlayersWithIP(String ipAddress, IPBan ipBan) {
        String kickMsg = MessageUtils.replacePlaceholders(
                plugin.getConfigManager().getMessageRaw("banip-message"),
                "ip", ipAddress,
                "staff", ipBan.getStaffName() != null ? ipBan.getStaffName() : "Console",
                "reason", ipBan.getReason(),
                "duration", ipBan.isPermanent() ? "Permanent" :
                        TimeUtils.formatDuration(ipBan.getExpirationTime() - System.currentTimeMillis()),
                "expires", ipBan.isPermanent() ? "Jamais" :
                        TimeUtils.formatDate(ipBan.getExpirationTime(),
                                plugin.getConfigManager().getDateFormat())
        );

        // Sur Folia, on itère sur les joueurs, mais le kick doit être schedulé par entité
        for (Player player : Bukkit.getOnlinePlayers()) {
            InetSocketAddress address = player.getAddress();
            if (address != null && address.getAddress().getHostAddress().equals(ipAddress)) {
                // Kick sur le thread de la région du joueur
                player.getScheduler().run(plugin, (task) -> {
                    player.kick(MessageUtils.toComponent(kickMsg));
                }, null);
            }
        }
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