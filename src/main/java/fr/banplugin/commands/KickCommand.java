package fr.banplugin.commands;

import fr.banplugin.AdvancedBanSystem;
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

public class KickCommand implements CommandExecutor, TabCompleter {

    private final AdvancedBanSystem plugin;

    public KickCommand(AdvancedBanSystem plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("bansystem.kick")) {
            sender.sendMessage(plugin.getConfigManager().getMessage("no-permission"));
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage(plugin.getConfigManager().getMessage("usage-kick"));
            return true;
        }

        String targetName = args[0];
        String reason = String.join(" ", Arrays.copyOfRange(args, 1, args.length));

        Player target = Bukkit.getPlayer(targetName);
        if (target == null || !target.isOnline()) {
            sender.sendMessage(plugin.getConfigManager().getMessage("player-not-online"));
            return true;
        }

        String staffName = sender.getName();

        // Préparation du message de kick
        String kickMsg = MessageUtils.replacePlaceholders(
                plugin.getConfigManager().getMessageRaw("kick-message"),
                "staff", staffName,
                "reason", reason
        );

        // SUR FOLIA : Le kick doit être effectué sur le thread de la région du joueur cible.
        target.getScheduler().run(plugin, (task) -> {
            target.kick(MessageUtils.toComponent(kickMsg));
        }, null);

        // Message de succès pour l'exécuteur
        String successMsg = MessageUtils.replacePlaceholders(
                plugin.getConfigManager().getMessage("kick-success"),
                "player", target.getName()
        );
        sender.sendMessage(successMsg);

        // Broadcast global (Folia gère la distribution aux différentes régions)
        String broadcastMsg = MessageUtils.replacePlaceholders(
                plugin.getConfigManager().getMessage("kick-broadcast"),
                "player", target.getName(),
                "staff", staffName,
                "reason", reason
        );
        Bukkit.broadcast(MessageUtils.toComponent(broadcastMsg), "bansystem.notify");

        // Notification Discord (Asynchrone via le bot)
        if (plugin.getDiscordBot() != null) {
            plugin.getDiscordBot().sendKickNotification(target.getName(), staffName, reason);
        }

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
            completions.addAll(plugin.getConfigManager().getPresetReasons());
        }

        return completions;
    }
}