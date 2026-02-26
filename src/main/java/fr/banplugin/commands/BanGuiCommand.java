package fr.banplugin.commands;

import fr.banplugin.AdvancedBanSystem;
import fr.banplugin.models.Ban;
import fr.banplugin.models.IPBan;
import fr.banplugin.utils.MessageUtils;
import fr.banplugin.utils.TimeUtils;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class BanGuiCommand implements CommandExecutor, Listener {

    private final AdvancedBanSystem plugin;
    private final Map<UUID, Integer> playerPages = new ConcurrentHashMap<>();
    private final Set<UUID> playersInGui = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final int ITEMS_PER_PAGE = 45;

    public BanGuiCommand(AdvancedBanSystem plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(MessageUtils.colorize("&cCette commande ne peut être exécutée que par un joueur."));
            return true;
        }

        if (!player.hasPermission("bansystem.gui")) {
            player.sendMessage(plugin.getConfigManager().getMessage("no-permission"));
            return true;
        }

        openBanGui(player, 0);
        return true;
    }

    public void openBanGui(Player player, int page) {
        // Accès DB asynchrone (Folia Safe)
        Bukkit.getServer().getAsyncScheduler().runNow(plugin, (scheduledTask) -> {
            try {
                // On récupère les données
                List<Ban> playerBans = plugin.getBanManager().getAllActiveBans().get();
                List<IPBan> ipBans = plugin.getDatabaseManager().getAllActiveIPBans();

                // Retour sur le thread de la région du joueur
                player.getScheduler().run(plugin, (task) -> {
                    playerPages.put(player.getUniqueId(), page);
                    playersInGui.add(player.getUniqueId());

                    String titleRaw = plugin.getConfigManager().getMessageRaw("messages.gui-title");
                    if (titleRaw == null) titleRaw = "Gestion des Bans";

                    Inventory inv = Bukkit.createInventory(null, 54, MessageUtils.toComponent(titleRaw));

                    int totalBans = playerBans.size() + ipBans.size();
                    int startIndex = page * ITEMS_PER_PAGE;
                    int endIndex = Math.min(startIndex + ITEMS_PER_PAGE, totalBans);

                    int slot = 0;
                    int currentIndex = 0;

                    // Remplissage Joueurs
                    for (Ban ban : playerBans) {
                        if (currentIndex >= startIndex && currentIndex < endIndex && slot < ITEMS_PER_PAGE) {
                            inv.setItem(slot++, createBanItem(ban));
                        }
                        currentIndex++;
                    }

                    // Remplissage IP
                    for (IPBan ipBan : ipBans) {
                        if (currentIndex >= startIndex && currentIndex < endIndex && slot < ITEMS_PER_PAGE) {
                            inv.setItem(slot++, createIPBanItem(ipBan));
                        }
                        currentIndex++;
                    }

                    // Navigation
                    if (page > 0) inv.setItem(45, createNavigationItem(Material.ARROW, "&ePage précédente"));
                    if (endIndex < totalBans) inv.setItem(53, createNavigationItem(Material.ARROW, "&ePage suivante"));

                    inv.setItem(49, createNavigationItem(Material.BARRIER, "&cFermer"));
                    inv.setItem(48, createInfoItem(totalBans, playerBans.size(), ipBans.size(), page));

                    player.openInventory(inv);
                }, null);
            } catch (Exception e) {
                plugin.getLogger().severe("Erreur lors du chargement du GUI: " + e.getMessage());
            }
        });
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        // Vérification par UUID (Folia Safe)
        if (!playersInGui.contains(player.getUniqueId())) return;

        event.setCancelled(true);

        if (event.getClickedInventory() == null || event.getClickedInventory().getHolder() != null) return;

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) return;

        int slot = event.getRawSlot();
        int currentPage = playerPages.getOrDefault(player.getUniqueId(), 0);

        if (slot == 45 && clicked.getType() == Material.ARROW) {
            openBanGui(player, currentPage - 1);
        } else if (slot == 53 && clicked.getType() == Material.ARROW) {
            openBanGui(player, currentPage + 1);
        } else if (slot == 49) {
            player.closeInventory();
        } else if (slot >= 0 && slot < ITEMS_PER_PAGE) {
            if (clicked.getType() == Material.PLAYER_HEAD) {
                handlePlayerBanClick(player, clicked, event.isLeftClick(), currentPage);
            } else if (clicked.getType() == Material.BARRIER) {
                handleIPBanClick(player, clicked, event.isLeftClick(), currentPage);
            }
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        playersInGui.remove(event.getPlayer().getUniqueId());
        playerPages.remove(event.getPlayer().getUniqueId());
    }

    private void handlePlayerBanClick(Player player, ItemStack item, boolean isLeftClick, int currentPage) {
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        if (meta == null || meta.getOwningPlayer() == null) return;
        String playerName = meta.getOwningPlayer().getName();
        if (playerName == null) return;

        if (isLeftClick) {
            if (!player.hasPermission("bansystem.unban")) return;
            player.closeInventory();

            // Exécution de commande console sur Folia
            Bukkit.getGlobalRegionScheduler().run(plugin, (task) -> {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "unban " + playerName);
            });

            // Refresh après 1 seconde
            player.getScheduler().runDelayed(plugin, (task) -> openBanGui(player, currentPage), null, 20L);
        } else {
            player.closeInventory();
            player.performCommand("baninfo " + playerName);
        }
    }

    private void handleIPBanClick(Player player, ItemStack item, boolean isLeftClick, int currentPage) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore()) return;

        String ipAddress = null;
        for (Component loreLine : meta.lore()) {
            String line = PlainTextComponentSerializer.plainText().serialize(loreLine);
            if (line.contains("Adresse:")) {
                ipAddress = line.split(":")[1].trim();
                break;
            }
        }

        if (ipAddress == null) return;
        final String finalIp = ipAddress;

        if (isLeftClick) {
            player.closeInventory();
            Bukkit.getGlobalRegionScheduler().run(plugin, (task) -> {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "unbanip " + finalIp);
            });
            player.getScheduler().runDelayed(plugin, (task) -> openBanGui(player, currentPage), null, 20L);
        } else {
            player.closeInventory();
            // Fetch asynchrone des détails
            Bukkit.getServer().getAsyncScheduler().runNow(plugin, (task) -> {
                try {
                    IPBan ipBan = plugin.getDatabaseManager().getActiveIPBan(finalIp);
                    if (ipBan != null) {
                        player.getScheduler().run(plugin, (t) -> {
                            player.sendMessage(MessageUtils.colorize("&cDétails IP: &e" + finalIp + " &7- Raison: &f" + ipBan.getReason()));
                        }, null);
                    }
                } catch (Exception ignored) {}
            });
        }
    }

    // --- Helpers Items ---

    private ItemStack createBanItem(Ban ban) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.displayName(MessageUtils.toComponent("&c&l" + ban.getPlayerName()));
        List<Component> lore = new ArrayList<>();
        lore.add(MessageUtils.toComponent("&7Raison: &f" + ban.getReason()));
        lore.add(MessageUtils.toComponent("&7Par: &e" + ban.getStaffName()));
        lore.add(MessageUtils.toComponent("&7Expire: &c" + (ban.isPermanent() ? "Jamais" : TimeUtils.formatDate(ban.getExpirationTime(), "dd/MM/yyyy"))));
        lore.add(Component.empty());
        lore.add(MessageUtils.toComponent("&aClic gauche: Débannir"));
        lore.add(MessageUtils.toComponent("&eClic droit: Infos"));
        meta.lore(lore);
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(ban.getPlayerUuid()));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createIPBanItem(IPBan ipBan) {
        ItemStack item = new ItemStack(Material.BARRIER);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(MessageUtils.toComponent("&4&lBAN IP"));
        List<Component> lore = new ArrayList<>();
        lore.add(MessageUtils.toComponent("&7Adresse: &f" + ipBan.getIpAddress()));
        lore.add(MessageUtils.toComponent("&7Raison: &f" + ipBan.getReason()));
        lore.add(Component.empty());
        lore.add(MessageUtils.toComponent("&aClic gauche: Débannir"));
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createNavigationItem(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(MessageUtils.toComponent(name != null ? name : "Page"));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createInfoItem(int total, int pBans, int iBans, int page) {
        ItemStack info = new ItemStack(Material.BOOK);
        ItemMeta meta = info.getItemMeta();
        meta.displayName(MessageUtils.toComponent("&e&lInformations"));
        meta.lore(List.of(
                MessageUtils.toComponent("&7Total: &e" + total),
                MessageUtils.toComponent("&7Joueurs: &e" + pBans),
                MessageUtils.toComponent("&7IPs: &e" + iBans),
                MessageUtils.toComponent("&7Page: &e" + (page + 1))
        ));
        info.setItemMeta(meta);
        return info;
    }
}