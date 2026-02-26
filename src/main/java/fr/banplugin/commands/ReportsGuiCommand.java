package fr.banplugin.commands;

import fr.banplugin.AdvancedBanSystem;
import fr.banplugin.models.Report;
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

import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ReportsGuiCommand implements CommandExecutor, Listener {

    private final AdvancedBanSystem plugin;
    private final Map<UUID, Integer> playerPages = new ConcurrentHashMap<>();
    // Système de tracking robuste pour Folia
    private final Set<UUID> playersInGui = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final int ITEMS_PER_PAGE = 45;

    public ReportsGuiCommand(AdvancedBanSystem plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(MessageUtils.colorize("&cSeul un joueur peut faire cela."));
            return true;
        }

        if (!player.hasPermission("bansystem.reports")) {
            player.sendMessage(plugin.getConfigManager().getMessage("no-permission"));
            return true;
        }

        openReportsGui(player, 0);
        return true;
    }

    private void openReportsGui(Player player, int page) {
        // Accès DB asynchrone (Folia safe)
        Bukkit.getServer().getAsyncScheduler().runNow(plugin, (task) -> {
            try {
                List<Report> reports = plugin.getDatabaseManager().getPendingReports();

                // Retour sur le thread du joueur pour manipuler l'UI
                player.getScheduler().run(plugin, (playerTask) -> {
                    playerPages.put(player.getUniqueId(), page);
                    playersInGui.add(player.getUniqueId());

                    String titleRaw = plugin.getConfigManager().getMessageRaw("messages.gui-reports-title");
                    if (titleRaw == null) titleRaw = "Reports en attente";

                    Component title = MessageUtils.toComponent(titleRaw);
                    Inventory inv = Bukkit.createInventory(null, 54, title);

                    int startIndex = page * ITEMS_PER_PAGE;
                    int endIndex = Math.min(startIndex + ITEMS_PER_PAGE, reports.size());

                    int slot = 0;
                    for (int i = startIndex; i < endIndex && slot < ITEMS_PER_PAGE; i++) {
                        inv.setItem(slot++, createReportItem(reports.get(i)));
                    }

                    // Navigation
                    if (page > 0) inv.setItem(45, createNavigationItem(Material.ARROW, "&ePage précédente"));
                    if (endIndex < reports.size()) inv.setItem(53, createNavigationItem(Material.ARROW, "&ePage suivante"));

                    inv.setItem(49, createNavigationItem(Material.BARRIER, "&cFermer"));
                    inv.setItem(48, createInfoItem(reports.size(), page));

                    player.openInventory(inv);
                }, null);
            } catch (Exception e) {
                plugin.getLogger().severe("Erreur chargement reports: " + e.getMessage());
            }
        });
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        // On vérifie si le joueur est dans NOTRE GUI via l'UUID
        if (!playersInGui.contains(player.getUniqueId())) return;

        event.setCancelled(true);

        if (event.getClickedInventory() == null || event.getClickedInventory().getHolder() != null) return;

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) return;

        int slot = event.getRawSlot();
        int currentPage = playerPages.getOrDefault(player.getUniqueId(), 0);

        if (slot == 45 && clicked.getType() == Material.ARROW) {
            openReportsGui(player, currentPage - 1);
        } else if (slot == 53 && clicked.getType() == Material.ARROW) {
            openReportsGui(player, currentPage + 1);
        } else if (slot == 49) {
            player.closeInventory();
        } else if (slot >= 0 && slot < ITEMS_PER_PAGE) {
            handleReportAction(player, clicked, event.isLeftClick(), currentPage);
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        // Nettoyage impératif pour éviter de bloquer les autres inventaires
        playersInGui.remove(event.getPlayer().getUniqueId());
        playerPages.remove(event.getPlayer().getUniqueId());
    }

    private void handleReportAction(Player player, ItemStack item, boolean isLeftClick, int currentPage) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore()) return;

        int reportId = -1;
        // Extraction sécurisée de l'ID depuis le Lore
        for (Component loreLine : meta.lore()) {
            String line = PlainTextComponentSerializer.plainText().serialize(loreLine);
            if (line.contains("ID: #")) {
                try {
                    reportId = Integer.parseInt(line.split("#")[1].trim());
                } catch (Exception ignored) {}
                break;
            }
        }

        if (reportId == -1) return;
        final int finalId = reportId;

        if (isLeftClick) {
            player.closeInventory();
            Bukkit.getServer().getAsyncScheduler().runNow(plugin, (task) -> {
                try {
                    plugin.getDatabaseManager().markReportHandled(finalId, player.getUniqueId(), player.getName());
                } catch (SQLException e) {
                    throw new RuntimeException(e);
                }
                player.getScheduler().run(plugin, (t) -> {
                    player.sendMessage(MessageUtils.colorize(plugin.getConfigManager().getPrefix() + "&aReport #" + finalId + " traité !"));
                    // Refresh après un court délai
                    player.getScheduler().runDelayed(plugin, (d) -> openReportsGui(player, currentPage), null, 10L);
                }, null);
            });
        } else {
            // Téléportation Folia-Safe
            SkullMeta skullMeta = (SkullMeta) meta;
            if (skullMeta.getOwningPlayer() != null) {
                Player target = Bukkit.getPlayer(skullMeta.getOwningPlayer().getUniqueId());
                if (target != null && target.isOnline()) {
                    player.closeInventory();
                    player.teleportAsync(target.getLocation()).thenAccept(success -> {
                        if (success) player.sendMessage(MessageUtils.colorize("&aTéléporté à " + target.getName()));
                    });
                } else {
                    player.sendMessage(MessageUtils.colorize("&cJoueur hors-ligne."));
                }
            }
        }
    }

    // --- Helpers items ---
    private ItemStack createReportItem(Report report) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.displayName(MessageUtils.toComponent("&c&l⚠ " + report.getReportedName()));

        List<Component> lore = new ArrayList<>();
        lore.add(MessageUtils.toComponent("&7Signalé par: &e" + report.getReporterName()));
        lore.add(MessageUtils.toComponent("&7Raison: &f" + report.getReason()));
        lore.add(MessageUtils.toComponent("&7ID: &8#" + report.getId()));
        lore.add(Component.empty());
        lore.add(MessageUtils.toComponent("&7Clic gauche: &aTraiter"));
        lore.add(MessageUtils.toComponent("&7Clic droit: &eTéléporter"));

        meta.lore(lore);
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(report.getReportedUuid()));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createNavigationItem(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(MessageUtils.toComponent(name));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createInfoItem(int total, int page) {
        ItemStack info = new ItemStack(Material.BOOK);
        ItemMeta meta = info.getItemMeta();
        meta.displayName(MessageUtils.toComponent("&e&lStats"));
        meta.lore(List.of(
                MessageUtils.toComponent("&7Total: &e" + total),
                MessageUtils.toComponent("&7Page: &e" + (page + 1))
        ));
        info.setItemMeta(meta);
        return info;
    }
}