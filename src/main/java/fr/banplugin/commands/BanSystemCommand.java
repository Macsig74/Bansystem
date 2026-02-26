package fr.banplugin.commands;

import fr.banplugin.AdvancedBanSystem;
import fr.banplugin.utils.MessageUtils;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class BanSystemCommand implements CommandExecutor {

    private final AdvancedBanSystem plugin;

    public BanSystemCommand(AdvancedBanSystem plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("bansystem.admin")) {
            sender.sendMessage(plugin.getConfigManager().getMessage("no-permission"));
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "reload":
                sender.sendMessage(MessageUtils.colorize(
                        plugin.getConfigManager().getPrefix() + "&eRechargement en cours..."));

                // Sur Folia, on effectue le reload de manière asynchrone pour ne pas
                // bloquer le thread de la région (surtout si la DB doit se reconnecter).
                Bukkit.getAsyncScheduler().runNow(plugin, (task) -> {
                    long startTime = System.currentTimeMillis();
                    plugin.reload();
                    long elapsed = System.currentTimeMillis() - startTime;

                    // On renvoie le message de succès au sender
                    sender.sendMessage(MessageUtils.colorize(
                            plugin.getConfigManager().getPrefix() +
                                    "&aConfiguration rechargée en &e" + elapsed + "ms&a!"));
                });
                break;

            case "help":
                sendHelp(sender);
                break;

            case "version":
            case "ver":
                sender.sendMessage(MessageUtils.colorize("&8&m------------------&r &c&lBAN SYSTEM &8&m------------------"));
                sender.sendMessage(MessageUtils.colorize("&7Version: &e" + plugin.getDescription().getVersion()));
                sender.sendMessage(MessageUtils.colorize("&7Auteur: &e" + String.join(", ", plugin.getDescription().getAuthors())));
                sender.sendMessage(MessageUtils.colorize("&7Discord: &e" +
                        (plugin.getDiscordBot() != null ? "&aConnecté" : "&cDéconnecté")));
                sender.sendMessage(MessageUtils.colorize("&8&m----------------------------------------"));
                break;

            case "stats":
                // Utilisation du CompletableFuture existant
                plugin.getBanManager().getAllActiveBans().thenAccept(bans -> {
                    // Pour l'affichage de stats complexes, on s'assure d'être synchrone au sender si c'est un joueur
                    if (sender instanceof Player player) {
                        player.getScheduler().run(plugin, (t) -> sendStats(player, bans.size(), bans), null);
                    } else {
                        sendStats(sender, bans.size(), bans);
                    }
                });
                break;

            default:
                sender.sendMessage(MessageUtils.colorize(
                        plugin.getConfigManager().getPrefix() +
                                "&cCommande inconnue. Utilisez &e/bansystem help"));
                break;
        }

        return true;
    }

    private void sendStats(CommandSender sender, int total, java.util.List<fr.banplugin.models.Ban> bans) {
        sender.sendMessage(MessageUtils.colorize("&8&m------------------&r &c&lSTATISTIQUES &8&m------------------"));
        sender.sendMessage(MessageUtils.colorize("&7Bans actifs: &e" + total));

        long permanentBans = bans.stream().filter(b -> b.isPermanent()).count();
        sender.sendMessage(MessageUtils.colorize("&7Bans permanents: &e" + permanentBans));
        sender.sendMessage(MessageUtils.colorize("&7Bans temporaires: &e" + (total - permanentBans)));
        sender.sendMessage(MessageUtils.colorize("&8&m----------------------------------------"));
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(MessageUtils.colorize("&8&m------------------&r &c&lBAN SYSTEM &8&m------------------"));
        sender.sendMessage(MessageUtils.colorize("&e/ban <joueur> <durée> <raison> &7- Bannir un joueur"));
        sender.sendMessage(MessageUtils.colorize("&e/unban <joueur> &7- Débannir un joueur"));
        sender.sendMessage(MessageUtils.colorize("&e/banip <ip|joueur> <durée> <raison> &7- Bannir une IP"));
        sender.sendMessage(MessageUtils.colorize("&e/unbanip <ip> &7- Débannir une IP"));
        sender.sendMessage(MessageUtils.colorize("&e/kick <joueur> <raison> &7- Expulser un joueur"));
        sender.sendMessage(MessageUtils.colorize("&e/baninfo <joueur> &7- Voir les infos d'un ban"));
        sender.sendMessage(MessageUtils.colorize("&e/bangui &7- Ouvrir le GUI de gestion"));
        sender.sendMessage(MessageUtils.colorize(""));
        sender.sendMessage(MessageUtils.colorize("&c&lAdmin:"));
        sender.sendMessage(MessageUtils.colorize("&e/bansystem reload &7- Recharger la config"));
        sender.sendMessage(MessageUtils.colorize("&e/bansystem version &7- Version du plugin"));
        sender.sendMessage(MessageUtils.colorize("&e/bansystem stats &7- Statistiques"));
        sender.sendMessage(MessageUtils.colorize("&8&m----------------------------------------"));
    }
}