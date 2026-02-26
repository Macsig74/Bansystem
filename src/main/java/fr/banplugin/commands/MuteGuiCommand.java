package fr.banplugin.commands;

import fr.banplugin.AdvancedBanSystem;
import fr.banplugin.models.Mute;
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

public class MuteGuiCommand implements CommandExecutor, Listener {

    private final AdvancedBanSystem plugin;
    // Map pour stocker la page actuelle du joueur (UUID pour éviter les fuites mémoire sur Folia)
    private final Map<UUID, Integer> playerPages = new ConcurrentHashMap<>();
    // Set pour vérifier si le joueur est bien dans ce GUI spécifique
    private final Set<UUID> playersInGui = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final int ITEMS_PER_PAGE = 45;

    public MuteGuiCommand(AdvancedBanSystem plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(MessageUtils.colorize("&cSeul un joueur peut faire cela."));
            return true;
        }

        if (!player.hasPermission("bansystem.mutegui")) {
            player.sendMessage(plugin.getConfigManager().getMessage("no-permission"));
            return true;
        }

        openMuteGui(player, 0);
        return true;
    }

    public void openMuteGui(Player player, int page) {
        // Folia : On exécute la requête SQL de manière asynchrone
        Bukkit.getServer().getAsyncScheduler().runNow(plugin, (scheduledTask) -> {
            try {
                // Utilise directement ton DatabaseManager
                List<Mute> activeMutes = plugin.getDatabaseManager().getAllActiveMutes();

                // Retour sur le thread de la région du joueur pour ouvrir l'inventaire
                player.getScheduler().run(plugin, (task) -> {
                    playerPages.put(player.getUniqueId(), page);
                    playersInGui.add(player.getUniqueId());

                    String titleRaw = plugin.getConfigManager().getMessageRaw("messages.gui-mute-title");
                    if (titleRaw == null) titleRaw = "&8Gestion des Mutes";

                    Inventory inv = Bukkit.createInventory(null, 54, MessageUtils.toComponent(titleRaw));

                    int startIndex = page * ITEMS_PER_PAGE;
                    int endIndex = Math.min(startIndex + ITEMS_PER_PAGE, activeMutes.size());

                    int slot = 0;
                    for (int i = startIndex; i < endIndex; i++) {
                        inv.setItem(slot++, createMuteItem(activeMutes.get(i)));
                    }

                    // --- Items de navigation ---
                    if (page > 0) {
                        inv.setItem(45, createNavigationItem(Material.ARROW, "&ePage précédente"));
                    }
                    if (endIndex < activeMutes.size()) {
                        inv.setItem(53, createNavigationItem(Material.ARROW, "&ePage suivante"));
                    }

                    inv.setItem(49, createNavigationItem(Material.BARRIER, "&cFermer"));
                    inv.setItem(48, createInfoItem(activeMutes.size(), page));

                    player.openInventory(inv);
                }, null);
            } catch (Exception e) {
                plugin.getLogger().severe("Erreur SQL MuteGUI: " + e.getMessage());
            }
        });
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        // Sécurité : On ne traite le clic que si l'UUID est dans notre Set
        if (!playersInGui.contains(player.getUniqueId())) return;

        event.setCancelled(true);

        // Empêcher les bugs si on clique hors de l'inventaire
        if (event.getClickedInventory() == null || event.getClickedInventory().getHolder() != null) return;

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) return;

        int slot = event.getRawSlot();
        int currentPage = playerPages.getOrDefault(player.getUniqueId(), 0);

        if (slot == 45 && clicked.getType() == Material.ARROW) {
            openMuteGui(player, currentPage - 1);
        } else if (slot == 53 && clicked.getType() == Material.ARROW) {
            openMuteGui(player, currentPage + 1);
        } else if (slot == 49) {
            player.closeInventory();
        } else if (slot >= 0 && slot < ITEMS_PER_PAGE && clicked.getType() == Material.PLAYER_HEAD) {
            handleMuteAction(player, clicked, event.isLeftClick(), currentPage);
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        // Nettoyage crucial pour Folia
        playersInGui.remove(event.getPlayer().getUniqueId());
        playerPages.remove(event.getPlayer().getUniqueId());
    }

    private void handleMuteAction(Player player, ItemStack item, boolean isLeftClick, int currentPage) {
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        if (meta == null || meta.getOwningPlayer() == null) return;
        String targetName = meta.getOwningPlayer().getName();
        if (targetName == null) return;

        if (isLeftClick) {
            // UNMUTE
            if (!player.hasPermission("bansystem.unmute")) return;
            player.closeInventory();

            // Sur Folia, dispatchCommand est global
            Bukkit.getGlobalRegionScheduler().run(plugin, (task) -> {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "unmute " + targetName);
            });

            // Refresh du GUI après un petit délai (15 ticks) pour laisser la DB se mettre à jour
            player.getScheduler().runDelayed(plugin, (t) -> openMuteGui(player, currentPage), null, 15L);
        } else {
            // INFO (Clic droit)
            player.closeInventory();
            player.performCommand("muteinfo " + targetName);
        }
    }

    // --- Génération d'items ---

    private ItemStack createMuteItem(Mute mute) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();

        meta.displayName(MessageUtils.toComponent("&6&l" + mute.getPlayerName()));

        List<Component> lore = new ArrayList<>();
        lore.add(MessageUtils.toComponent("&7Raison: &f" + mute.getReason()));
        lore.add(MessageUtils.toComponent("&7Par: &e" + mute.getStaffName()));

        // Utilisation de la logique de ton modèle Mute
        String expireStr = mute.isPermanent() ? "&cJamais" : TimeUtils.formatDate(mute.getExpirationTime(), "dd/MM/yyyy HH:mm");
        lore.add(MessageUtils.toComponent("&7Expire: &c" + expireStr));

        lore.add(Component.empty());
        lore.add(MessageUtils.toComponent("&aClic gauche: &lDÉMUTER"));
        lore.add(MessageUtils.toComponent("&eClic droit: &lDÉTAILS"));

        meta.lore(lore);
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(mute.getPlayerUuid()));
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
        ItemStack item = new ItemStack(Material.BOOK);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(MessageUtils.toComponent("&b&lInformations"));
        meta.lore(List.of(
                MessageUtils.toComponent("&7Mutes actifs: &e" + total),
                MessageUtils.toComponent("&7Page actuelle: &e" + (page + 1))
        ));
        item.setItemMeta(meta);
        return item;
    }
}