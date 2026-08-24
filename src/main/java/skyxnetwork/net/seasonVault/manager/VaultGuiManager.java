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
 * Custom vault GUI: rendering (filler/locked/navigation items), paging beyond
 * one page of slots, and deposit/withdraw handling with blacklist and economy
 * checks.
 *
 * <p>Navigation layout (when paged):
 * <pre>
 *   [ 0] [ 1] [ 2] [ 3] [ 4] [ 5] [ 6] [ 7] [ 8]
 *   ...
 *   [Prev] [ ..items.. ] [Next]
 * </pre>
 * Previous-page button is at the first slot of the last row,
 * Next-page button is at the last slot of the last row.</p>
 *
 * <p>The {@link Session#data} map is the single source of truth; the inventory
 * only mirrors it. Every click in the top inventory is cancelled and handled
 * manually, which makes item loss or duplication impossible regardless of the
 * Minecraft version.</p>
 */
public final class VaultGuiManager {

    private final SeasonVault plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final Map<UUID, VaultData> pendingSaves = new ConcurrentHashMap<>();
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
        int maxSlots;
        int page;
        int pageSize;
        int slotsPerPage;
        boolean paged;
        Inventory inventory;

        /** Physical inventory slot of the Previous-page button (-1 when not paged). */
        int navPrev;
        /** Physical inventory slot of the Next-page button (-1 when not paged). */
        int navNext;

        /** Built once per open; reused on every render. */
        ItemStack cachedLocked;
        ItemStack cachedFiller;
        ItemStack cachedUnavailable;
        ItemStack cachedPrev;
        ItemStack cachedNext;

        /** Dirty flag: set on every mutation, cleared by saveAsync. */
        boolean dirty;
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

        int guiMaxRows = plugin.getConfigManager().getGuiRows();
        int maxSlots = plugin.getConfigManager().getMaxSlots();
        session.maxSlots = maxSlots;
        int neededRows = (int) Math.ceil(maxSlots / 9.0);
        int rows = Math.max(1, Math.min(guiMaxRows, neededRows));
        session.pageSize = rows * 9;
        session.paged = rows > 1 && capacity > (rows - 1) * 9;

        // When paged: items fill all rows EXCEPT the last one.
        // Last row = Prev (left) + filler + Next (right).
        // When NOT paged: all rows are item/locked area, no nav.
        session.slotsPerPage = session.paged ? (rows - 1) * 9 : session.pageSize;
        session.navPrev = session.paged ? (rows - 1) * 9 : -1;
        session.navNext = session.paged ? session.pageSize - 1 : -1;

        session.cachedLocked = buildLockedItem();
        session.cachedFiller = buildFillerItem();
        session.cachedUnavailable = buildUnavailableItem();
        session.cachedPrev = buildNavItem(true);
        session.cachedNext = buildNavItem(false);

        session.inventory = Bukkit.createInventory(null, session.pageSize,
                TextUtil.parse(plugin.getConfigManager().getGuiTitle()));
        render(session);
        viewer.openInventory(session.inventory);
        sessions.put(viewerId, session);
    }

    // ------------------------------------------------------------------ render

    private void render(Session session) {
        boolean hasNext = hasNextPage(session);
        boolean hasPrev = session.page > 0;
        int navPrev = session.navPrev;
        int navNext = session.navNext;

        for (int i = 0; i < session.pageSize; i++) {
            ItemStack desired;
            if (session.paged && i == navPrev) {
                desired = hasPrev ? session.cachedPrev : session.cachedUnavailable;
            } else if (session.paged && i == navNext) {
                desired = hasNext ? session.cachedNext : session.cachedUnavailable;
            } else if (session.paged && i >= navPrev) {
                // Last row, non-nav slot = unavailable (not part of the vault)
                desired = session.cachedUnavailable;
            } else {
                int global = session.paged
                        ? session.page * session.slotsPerPage + i
                        : i;
                if (global >= session.capacity) {
                    // Beyond the player's capacity: "Locked" when still within the
                    // server's max-slots (purchasable), otherwise unavailable.
                    desired = global >= session.maxSlots
                            ? session.cachedUnavailable
                            : session.cachedLocked;
                } else {
                    ItemStack stored = session.data.getItems().get(global);
                    desired = stored == null ? session.cachedFiller : stored;
                }
            }
            ItemStack clone = desired == null ? null : desired.clone();
            if (!itemMatch(session.inventory.getItem(i), clone)) {
                session.inventory.setItem(i, clone);
            }
        }
    }

    /**
     * Lightweight comparison to avoid unnecessary setItem calls (which each
     * trigger a packet to the client).
     */
    private static boolean itemMatch(ItemStack a, ItemStack b) {
        if (a == null) return b == null;
        if (b == null) return false;
        return a.equals(b);
    }

    private boolean hasNextPage(Session session) {
        return (session.page + 1) * session.slotsPerPage < session.capacity;
    }

    // --------------------------------------------------------- item builders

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

    private ItemStack buildUnavailableItem() {
        var cfg = plugin.getConfigManager();
        return buildGuiItem(cfg.getGuiUnavailableMaterial(), cfg.getGuiUnavailableName(),
                null, cfg.getGuiUnavailableCustomId(), cfg.getGuiUnavailableModelData());
    }

    private ItemStack buildNavItem(boolean previous) {
        var cfg = plugin.getConfigManager();
        Material material = previous ? cfg.getGuiPrevPageMaterial() : cfg.getGuiNextPageMaterial();
        String name = previous ? cfg.getGuiPrevPageName() : cfg.getGuiNextPageName();
        return buildGuiItem(material, name, null, null, 0);
    }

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
    @SuppressWarnings("deprecation")
    public boolean handleClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return false;
        Session session = sessions.get(player.getUniqueId());
        if (session == null) return false;

        Inventory top = event.getView().getTopInventory();

        if (event.getRawSlot() >= top.getSize() || event.getRawSlot() < 0) {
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

        int slot = event.getSlot();

        // --- navigation buttons (allowed for both normal and admin view) ---
        if (session.paged && slot == session.navNext) {
            if (hasNextPage(session)) {
                session.page++;
                render(session);
            }
            return true;
        }
        if (session.paged && slot == session.navPrev) {
            if (session.page > 0) {
                session.page--;
                render(session);
            }
            return true;
        }
        // Last row filler slots (when paged) — consume silently
        if (session.paged && slot >= session.navPrev) {
            return true;
        }

        if (session.adminView) {
            return true;
        }

        int global = session.paged
                ? session.page * session.slotsPerPage + slot
                : slot;
        if (global < 0 || global >= session.capacity) {
            if (global < session.maxSlots) {
                plugin.getMessages().send(player, "slot-locked");
            }
            return true;
        }

        ClickType type = event.getClick();
        if (type != ClickType.LEFT && type != ClickType.RIGHT) {
            return true;
        }

        ItemStack cursor = event.getCursor();
        ItemStack current = session.data.getItems().get(global);

        if (cursor == null || cursor.getType().isAir()) {
            // Withdraw
            if (current == null) return true;
            event.setCursor(current.clone());
            session.data.getItems().remove(global);
            plugin.getLogManager().log(LogManager.LogAction.WITHDRAW,
                    session.owner, player.getName(), current, global);
            plugin.getVaultManager().updateUsedSlots(session.owner, session.data.getItems().size());
            markDirty(session);
            renderSingleSlot(session, slot, global);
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
            markDirty(session);
            renderSingleSlot(session, slot, global);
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
        markDirty(session);
        renderSingleSlot(session, slot, global);
        return true;
    }

    /**
     * Updates only the single physical slot that was modified by a
     * deposit/withdraw/merge — avoids a full54-slot re-render.
     */
    private void renderSingleSlot(Session session, int physicalSlot, int global) {
        ItemStack stored = session.data.getItems().get(global);
        ItemStack item;
        if (global < 0 || global >= session.capacity) {
            item = global >= session.maxSlots ? session.cachedUnavailable : session.cachedLocked;
        } else {
            item = stored == null ? session.cachedFiller : stored;
        }
        session.inventory.setItem(physicalSlot, item == null ? null : item.clone());
    }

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

    public boolean handleDrag(int rawSlot, Inventory topInventory) {
        return rawSlot < topInventory.getSize();
    }

    // ------------------------------------------------------------------- close

    public void handleClose(Player viewer) {
        Session session = sessions.remove(viewer.getUniqueId());
        if (session != null && !session.adminView) {
            saveAsync(session);
        }
    }

    // -------------------------------------------------------------------- save

    private void markDirty(Session session) {
        session.dirty = true;
        // Schedule a deferred save so rapid clicks collapse into one snapshot.
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (session.dirty) {
                session.dirty = false;
                saveAsync(session);
            }
        }, 4L); // 200 ms debounce
    }

    /**
     * Clones the session data off the hot path and hands it to the storage
     * worker. The clone happens on the main thread (required for thread safety
     * with the live HashMap) but only when there is actually something to write.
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

    public void saveOpenSessions() {
        for (Map.Entry<UUID, VaultData> entry : new ArrayList<>(pendingSaves.entrySet())) {
            saveSnapshot(entry.getKey(), entry.getValue());
        }
        for (Session session : new ArrayList<>(sessions.values())) {
            if (!session.adminView) {
                session.dirty = false;
                saveAsync(session);
            }
        }
    }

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
