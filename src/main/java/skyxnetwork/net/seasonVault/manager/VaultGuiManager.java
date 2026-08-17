package skyxnetwork.net.seasonvault.manager;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import skyxnetwork.net.seasonvault.SeasonVault;
import skyxnetwork.net.seasonvault.data.VaultData;
import skyxnetwork.net.seasonvault.util.ItemUtil;
import skyxnetwork.net.seasonvault.util.TextUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Custom vault GUI: rendering (filler/locked/navigation items), paging beyond 53
 * slots, and deposit/withdraw handling with blacklist and economy checks.
 *
 * <p>The {@link Session#data} map is the single source of truth; the inventory
 * only mirrors it. Every click in the top inventory is cancelled and handled
 * manually, which makes item loss or duplication impossible regardless of the
 * Minecraft version.</p>
 */
public final class VaultGuiManager {

    private final SeasonVault plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();

    public VaultGuiManager(SeasonVault plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ session

    private static final class Session {
        UUID viewer;
        UUID owner;
        boolean adminView;
        VaultData data;
        int capacity;
        int page;
        int pageSize;
        int slotsPerPage;
        boolean paged;
        Inventory inventory;
    }

    public boolean isSession(UUID viewer) {
        return sessions.containsKey(viewer);
    }

    // -------------------------------------------------------------------- open

    public void open(Player viewer, UUID owner, boolean adminView, VaultData data, int capacity) {
        UUID viewerId = viewer.getUniqueId();
        Session previous = sessions.remove(viewerId);
        if (previous != null && !previous.adminView) {
            saveAsync(previous);
        }

        Session session = new Session();
        session.viewer = viewerId;
        session.owner = owner;
        session.adminView = adminView;
        session.data = data;
        session.capacity = capacity;

        int rows = plugin.getConfigManager().getGuiRows();
        session.pageSize = rows * 9;
        // When the vault is bigger than the GUI, the last two slots of the last
        // row become the previous/next page buttons.
        session.paged = capacity > session.pageSize;
        session.slotsPerPage = session.paged ? session.pageSize - 2 : session.pageSize;

        session.inventory = Bukkit.createInventory(null, session.pageSize,
                TextUtil.parse(plugin.getConfigManager().getGuiTitle()));
        render(session);
        viewer.openInventory(session.inventory);
        sessions.put(viewerId, session);
    }

    // ------------------------------------------------------------------ render

    private void render(Session session) {
        ItemStack locked = buildLockedItem();
        ItemStack filler = buildFillerItem();
        ItemStack previous = buildNavItem(true);
        ItemStack next = buildNavItem(false);

        for (int i = 0; i < session.pageSize; i++) {
            ItemStack item;
            if (session.paged && i == session.pageSize - 2) {
                item = session.page > 0 ? previous : locked;
            } else if (session.paged && i == session.pageSize - 1) {
                item = hasNextPage(session) ? next : locked;
            } else {
                int global = session.page * session.slotsPerPage + i;
                if (global >= session.capacity) {
                    item = locked;
                } else {
                    ItemStack stored = session.data.getItems().get(global);
                    item = stored == null ? filler : stored;
                }
            }
            session.inventory.setItem(i, item == null ? null : item.clone());
        }
    }

    private boolean hasNextPage(Session session) {
        return (session.page + 1) * session.slotsPerPage < session.capacity;
    }

    private ItemStack buildLockedItem() {
        var cfg = plugin.getConfigManager();
        return buildGuiItem(cfg.getGuiLockedMaterial(), cfg.getGuiLockedName(),
                cfg.getGuiLockedLore(), null, 0);
    }

    private ItemStack buildFillerItem() {
        var cfg = plugin.getConfigManager();
        return buildGuiItem(cfg.getGuiFillerMaterial(), cfg.getGuiFillerName(),
                null, cfg.getGuiFillerCustomId(), cfg.getGuiFillerModelData());
    }

    private ItemStack buildNavItem(boolean previous) {
        var cfg = plugin.getConfigManager();
        Material material = previous ? cfg.getGuiPrevPageMaterial() : cfg.getGuiNextPageMaterial();
        String name = previous ? cfg.getGuiPrevPageName() : cfg.getGuiNextPageName();
        return buildGuiItem(material, name, null, null, 0);
    }

    /**
     * Builds a decorative GUI item: a custom ItemsAdder/Oraxen item when a
     * custom-id is configured, otherwise a vanilla material with optional
     * display name, lore and custom model data.
     */
    private ItemStack buildGuiItem(Material material, String name, List<String> lore,
                                   String customId, int modelData) {
        if (customId != null && !customId.isEmpty()) {
            ItemStack custom = plugin.getCustomItemManager().buildItem(customId, 1);
            if (custom != null) return custom;
        }
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (name != null && !name.isEmpty()) {
                meta.displayName(TextUtil.parse(name));
            }
            if (lore != null && !lore.isEmpty()) {
                List<Component> components = new ArrayList<>();
                for (String line : lore) {
                    components.add(TextUtil.parse(line));
                }
                meta.lore(components);
            }
            if (modelData > 0) {
                meta.setCustomModelData(modelData);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    // ------------------------------------------------------------------- click

    /**
     * Handles a click by a player with an open vault GUI.
     *
     * @return true when the click belonged to a vault GUI (and was consumed)
     */
    // setCursor is marked deprecated by modern Paper API snapshots in favor of
    // setCurrentItem, but the old method is what exists on 1.20.1 server builds -
    // the oldest runtime we support - so it is kept on purpose.
    @SuppressWarnings("deprecation")
    public boolean handleClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return false;
        Session session = sessions.get(player.getUniqueId());
        if (session == null) return false;

        Inventory top = event.getView().getTopInventory();

        if (event.getRawSlot() >= top.getSize()) {
            // Clicks in the player's own inventory: only block shift-clicks and
            // double-clicks, which would move items into (or collect filler items
            // from) the vault GUI and bypass our slot management.
            ClickType type = event.getClick();
            if (type == ClickType.SHIFT_LEFT || type == ClickType.SHIFT_RIGHT
                    || type == ClickType.DOUBLE_CLICK) {
                event.setCancelled(true);
                plugin.getMessages().send(player, "no-shift-click");
            }
            return true;
        }

        // Everything inside the vault GUI is fully controlled by the plugin.
        event.setCancelled(true);
        if (session.adminView) {
            return true;
        }

        int slot = event.getSlot();
        if (session.paged && slot == session.pageSize - 1) {
            if (hasNextPage(session)) {
                session.page++;
                render(session);
            }
            return true;
        }
        if (session.paged && slot == session.pageSize - 2) {
            if (session.page > 0) {
                session.page--;
                render(session);
            }
            return true;
        }

        int global = session.page * session.slotsPerPage + slot;
        if (global >= session.capacity) {
            plugin.getMessages().send(player, "slot-locked");
            return true;
        }

        ClickType type = event.getClick();
        if (type != ClickType.LEFT && type != ClickType.RIGHT) {
            return true;
        }

        ItemStack cursor = event.getCursor();
        ItemStack current = session.data.getItems().get(global);

        if (cursor == null || cursor.getType().isAir()) {
            // Withdraw: pick the stored item up with the cursor.
            if (current == null) return true;
            event.setCursor(current.clone());
            session.data.getItems().remove(global);
            plugin.getLogManager().log(LogManager.LogAction.WITHDRAW,
                    session.owner, player.getName(), current, global);
            plugin.getVaultManager().updateUsedSlots(session.owner, session.data.getItems().size());
            render(session);
            return true;
        }

        if (current == null) {
            // Deposit into an empty slot.
            if (!canDeposit(player, cursor)) return true;
            event.setCursor(null);
            session.data.getItems().put(global, cursor.clone());
            plugin.getLogManager().log(LogManager.LogAction.DEPOSIT,
                    session.owner, player.getName(), cursor, global);
            plugin.getVaultManager().updateUsedSlots(session.owner, session.data.getItems().size());
            render(session);
            return true;
        }

        // Merge into an occupied slot.
        if (!cursor.isSimilar(current)) {
            plugin.getMessages().send(player, "slot-occupied");
            return true;
        }
        int maxStack = current.getMaxStackSize();
        if (current.getAmount() >= maxStack) {
            plugin.getMessages().send(player, "slot-occupied");
            return true;
        }
        if (!canDeposit(player, cursor)) return true;
        int moved = Math.min(cursor.getAmount(), maxStack - current.getAmount());
        current.setAmount(current.getAmount() + moved);
        cursor.setAmount(cursor.getAmount() - moved);
        if (cursor.getAmount() <= 0) {
            event.setCursor(null);
        }
        ItemStack deposited = cursor.clone();
        deposited.setAmount(moved);
        plugin.getLogManager().log(LogManager.LogAction.DEPOSIT,
                session.owner, player.getName(), deposited, global);
        render(session);
        return true;
    }

    /**
     * Blacklist + economy checks shared by every deposit path.
     */
    private boolean canDeposit(Player player, ItemStack cursor) {
        if (plugin.getBlacklistManager().isBlacklisted(cursor)) {
            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("item", ItemUtil.describe(cursor, plugin.getCustomItemManager().getItemId(cursor)));
            plugin.getMessages().send(player, "blacklisted", placeholders);
            return false;
        }
        EconomyManager economy = plugin.getEconomyManager();
        if (economy != null && !economy.chargeDeposit(player)) {
            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("cost", economy.format(economy.getDepositCost()));
            plugin.getMessages().send(player, "economy-deposit-fail", placeholders);
            return false;
        }
        return true;
    }

    // -------------------------------------------------------------------- drag

    /**
     * @return true when the drag touched a vault GUI (and was consumed)
     */
    public boolean handleDrag(int rawSlot, Inventory topInventory) {
        return rawSlot < topInventory.getSize();
    }

    // ------------------------------------------------------------------- close

    /**
     * Removes the session (GUI closed / player quit) and schedules an async save.
     */
    public void handleClose(Player viewer) {
        Session session = sessions.remove(viewer.getUniqueId());
        if (session != null && !session.adminView) {
            saveAsync(session);
        }
    }

    // -------------------------------------------------------------------- save

    private void saveAsync(Session session) {
        // Snapshot on the main thread; serialization and the JDBC write happen on
        // the storage worker thread.
        VaultData snapshot = new VaultData();
        for (Map.Entry<Integer, ItemStack> entry : session.data.getItems().entrySet()) {
            snapshot.getItems().put(entry.getKey(), entry.getValue().clone());
        }
        Player owner = plugin.getServer().getPlayer(session.owner);
        int bonus = owner != null
                ? plugin.getVaultManager().computeBonusSlots(owner)
                : session.data.getBonusSlots();
        snapshot.setBonusSlots(bonus);
        plugin.getVaultManager().updateUsedSlots(session.owner, snapshot.getItems().size());
        plugin.getStorageManager().save(session.owner, snapshot);
    }

    /**
     * Periodic auto-save of every open vault (config: storage.save-interval-ticks).
     */
    public void saveOpenSessions() {
        for (Session session : new ArrayList<>(sessions.values())) {
            if (!session.adminView) {
                saveAsync(session);
            }
        }
    }

    /**
     * Synchronous save of all open vaults, used during plugin shutdown where an
     * async write could be cancelled before finishing.
     */
    public void saveOpenSessionsBlocking() {
        for (Session session : new ArrayList<>(sessions.values())) {
            if (session.adminView) continue;
            VaultData snapshot = new VaultData();
            for (Map.Entry<Integer, ItemStack> entry : session.data.getItems().entrySet()) {
                snapshot.getItems().put(entry.getKey(), entry.getValue().clone());
            }
            Player owner = plugin.getServer().getPlayer(session.owner);
            int bonus = owner != null
                    ? plugin.getVaultManager().computeBonusSlots(owner)
                    : session.data.getBonusSlots();
            snapshot.setBonusSlots(bonus);
            plugin.getStorageManager().saveBlocking(session.owner, snapshot);
        }
        sessions.clear();
    }
}
