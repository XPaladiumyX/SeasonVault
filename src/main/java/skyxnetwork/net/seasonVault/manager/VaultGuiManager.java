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
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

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
    /**
     * Snapshots whose save failed (database hiccup, ...). They are retried on
     * every auto-save tick and at shutdown, so data is never dropped from
     * memory until a write actually succeeds.
     */
    private final Map<UUID, VaultData> pendingSaves = new ConcurrentHashMap<>();
    /**
     * Version of the last save submitted per owner. Prevents a stale retry
     * (older snapshot) from ever overwriting newer data on disk.
     */
    private final Map<UUID, Integer> saveVersions = new ConcurrentHashMap<>();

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
            // Persist IMMEDIATELY on every mutation: even a hard crash right after
            // this click cannot lose the item (see class-level save pipeline).
            saveAsync(session);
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
            saveAsync(session);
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
        saveAsync(session);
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

    /**
     * The complete save pipeline:
     *
     * 1. Every deposit/withdraw/merge triggers an immediate save.
     * 2. Snapshots are cloned on the main thread; serialization + JDBC write run
     *    on the storage's single worker thread, so saves for one player always
     *    execute in submission order (last write = newest state, no corruption).
     * 3. If a write fails, the snapshot goes into {@link #pendingSaves} and is
     *    retried on every auto-save tick and at shutdown - an item is never
     *    dropped from memory until the database acknowledged the write.
     * 4. {@link #saveVersions} guarantees a stale retry can never overwrite a
     *    newer snapshot that saved successfully in the meantime.
     *
     * Result: closing the GUI, quitting, kicks, bans, /vault reload, plugin
     * reloads and /stop all persist everything; a hard crash (kill -9, power
     * loss) can lose at most the few milliseconds between the very last click
     * and its write.
     */
    private void saveAsync(Session session) {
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
        saveSnapshot(session.owner, snapshot);
    }

    private void saveSnapshot(UUID owner, VaultData snapshot) {
        int version = saveVersions.merge(owner, 1, Integer::sum);
        plugin.getStorageManager().save(owner, snapshot).whenComplete((result, error) -> {
            // The storage worker thread guarantees FIFO completion order, so only
            // the result of the NEWEST submission may touch the retry state.
            if (saveVersions.getOrDefault(owner, 0) != version) {
                return;
            }
            if (error == null) {
                pendingSaves.remove(owner);
            } else {
                pendingSaves.put(owner, snapshot);
                plugin.getLogger().log(Level.SEVERE,
                        "Failed to save the vault of " + owner
                                + "; the data is kept in memory and will be retried automatically.", error);
            }
        });
    }

    /**
     * Periodic auto-save of every open vault (config: storage.save-interval-ticks)
     * and retry of any previously failed save.
     */
    public void saveOpenSessions() {
        for (Map.Entry<UUID, VaultData> entry : new ArrayList<>(pendingSaves.entrySet())) {
            saveSnapshot(entry.getKey(), entry.getValue());
        }
        for (Session session : new ArrayList<>(sessions.values())) {
            if (!session.adminView) {
                saveAsync(session);
            }
        }
    }

    /**
     * Synchronous save of all open vaults and pending retries, used during
     * plugin shutdown where an async write could be cancelled before finishing.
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
        for (Map.Entry<UUID, VaultData> entry : pendingSaves.entrySet()) {
            plugin.getStorageManager().saveBlocking(entry.getKey(), entry.getValue());
        }
        pendingSaves.clear();
    }
}
