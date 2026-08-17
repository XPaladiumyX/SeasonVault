package skyxnetwork.net.seasonvault.manager;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import skyxnetwork.net.seasonvault.SeasonVault;
import skyxnetwork.net.seasonvault.data.VaultData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * High-level vault lifecycle: opening (with permissions/cooldown/economy checks),
 * capacity computation from the dynamic permission map, slot breakdown, and clearing.
 */
public final class VaultManager {

    private final SeasonVault plugin;

    /**
     * Last-known used-slot counts, updated whenever a vault is loaded or saved.
     * Used by the PlaceholderAPI expansion, which must answer synchronously.
     */
    private final Map<UUID, Integer> usedSlotsCache = new ConcurrentHashMap<>();

    public VaultManager(SeasonVault plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ opening

    /**
     * Opens the player's own vault (command or vault block). Applies the permission
     * check, the always-active base cooldown, the optional extra cooldown and the
     * optional open cost.
     */
    public void openOwn(Player player) {
        if (!player.hasPermission("seasonvault.use")) {
            plugin.getMessages().send(player, "no-permission");
            return;
        }
        if (!plugin.getStorageManager().isAvailable()) {
            plugin.getMessages().send(player, "storage-unavailable");
            return;
        }
        UUID uuid = player.getUniqueId();
        CooldownManager cooldowns = plugin.getCooldownManager();
        if (!cooldowns.canOpen(uuid)) {
            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("time", String.valueOf(cooldowns.getRemainingSeconds(uuid)));
            plugin.getMessages().send(player, "cooldown", placeholders);
            return;
        }
        EconomyManager economy = plugin.getEconomyManager();
        if (economy != null && !economy.canChargeOpen(player)) {
            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("cost", economy.format(economy.getOpenCost()));
            plugin.getMessages().send(player, "economy-open-fail", placeholders);
            return;
        }
        cooldowns.markOpen(uuid);
        if (economy != null) economy.chargeOpen(player);
        loadAndOpen(player, uuid, false, player.getName());
    }

    /**
     * Opens a read-only view of another player's vault (admin). No cooldown, no cost.
     */
    public void openAdmin(CommandSender sender, String targetName) {
        if (!sender.hasPermission("seasonvault.admin")) {
            plugin.getMessages().send(sender, "no-permission");
            return;
        }
        if (!(sender instanceof Player admin)) {
            plugin.getMessages().send(sender, "player-only");
            return;
        }
        if (!plugin.getStorageManager().isAvailable()) {
            plugin.getMessages().send(admin, "storage-unavailable");
            return;
        }
        OfflinePlayer target = resolvePlayer(targetName);
        if (target == null) {
            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("player", targetName);
            plugin.getMessages().send(admin, "invalid-player", placeholders);
            return;
        }
        loadAndOpen(admin, target.getUniqueId(), true, targetName);
    }

    private void loadAndOpen(Player viewer, UUID owner, boolean adminView, String ownerName) {
        plugin.getStorageManager().load(owner).thenAcceptAsync(data -> {
            int capacity = capacityOf(owner, data);
            // Check for overflow (only for non-admin view)
            if (!adminView) {
                handleOverflow(viewer, data, capacity);
                // Recalculate capacity after overflow removal
                capacity = capacityOf(owner, data);
            }
            updateUsedSlots(owner, data.getItems().size());
            plugin.getGuiManager().open(viewer, owner, adminView, data, capacity);
            if (adminView) {
                Map<String, String> placeholders = new HashMap<>();
                placeholders.put("player", ownerName);
                plugin.getMessages().send(viewer, "admin-opened", placeholders);
            } else {
                plugin.getMessages().send(viewer, "vault-opened");
            }
        }, plugin.getStorageManager().mainThreadExecutor()).exceptionally(ex -> {
            plugin.getLogger().log(Level.SEVERE, "Failed to load vault for " + owner, ex);
            plugin.getMessages().send(viewer, "storage-unavailable");
            return null;
        });
    }

    // ---------------------------------------------------------------- capacity

    /**
     * Total capacity = base + all granted bonus permissions, capped by max-slots.
     * For offline players the bonus comes from the last saved snapshot.
     */
    public int capacityOf(UUID uuid, VaultData data) {
        Player player = plugin.getServer().getPlayer(uuid);
        int base = plugin.getConfigManager().getDefaultSlots();
        int bonus = player != null ? computeBonusSlots(player) : data.getBonusSlots();
        return Math.min(base + bonus, plugin.getConfigManager().getMaxSlots());
    }

    /**
     * Sums the bonuses of every granted slot permission (additive by design).
     * Only permissions listed in config.yml bonus-permissions are considered.
     */
    public int computeBonusSlots(Player player) {
        int bonus = 0;
        Map<String, Integer> configPerms = plugin.getConfigManager().getBonusPermissions();
        for (Map.Entry<String, Integer> entry : configPerms.entrySet()) {
            if (player.hasPermission(entry.getKey())) {
                bonus += entry.getValue();
            }
        }
        return bonus;
    }

    /**
     * The exact bonus nodes granted to a player, used by /vault slots.
     * Only permissions listed in config.yml bonus-permissions are checked.
     */
    public List<Map.Entry<String, Integer>> grantedBonusNodes(Player player) {
        List<Map.Entry<String, Integer>> granted = new ArrayList<>();
        Map<String, Integer> configPerms = plugin.getConfigManager().getBonusPermissions();
        for (Map.Entry<String, Integer> entry : configPerms.entrySet()) {
            if (player.hasPermission(entry.getKey())) {
                granted.add(entry);
            }
        }
        return granted;
    }

    // ------------------------------------------------------------------- slots

    /**
     * /vault slots [player]: shows the slot breakdown (base + per-permission bonus
     * + total + used). The used count is loaded from the database asynchronously.
     */
    public void showSlots(CommandSender sender, String[] args) {
        if (args.length >= 2) {
            if (!sender.hasPermission("seasonvault.admin")) {
                plugin.getMessages().send(sender, "no-permission");
                return;
            }
            OfflinePlayer target = resolvePlayer(args[1]);
            if (target == null) {
                Map<String, String> placeholders = new HashMap<>();
                placeholders.put("player", args[1]);
                plugin.getMessages().send(sender, "invalid-player", placeholders);
                return;
            }
            plugin.getStorageManager().load(target.getUniqueId()).thenAcceptAsync(
                    data -> sendSlotsMessage(sender, target.getName(), target.getUniqueId(), data),
                    plugin.getStorageManager().mainThreadExecutor());
        } else {
            if (!(sender instanceof Player player)) {
                plugin.getMessages().send(sender, "player-only");
                return;
            }
            if (!player.hasPermission("seasonvault.use")) {
                plugin.getMessages().send(sender, "no-permission");
                return;
            }
            plugin.getStorageManager().load(player.getUniqueId()).thenAcceptAsync(
                    data -> sendSlotsMessage(sender, player.getName(), player.getUniqueId(), data),
                    plugin.getStorageManager().mainThreadExecutor());
        }
    }

    private void sendSlotsMessage(CommandSender sender, String name, UUID uuid, VaultData data) {
        Player online = plugin.getServer().getPlayer(uuid);
        int base = plugin.getConfigManager().getDefaultSlots();
        int bonus = online != null ? computeBonusSlots(online) : data.getBonusSlots();
        int total = Math.min(base + bonus, plugin.getConfigManager().getMaxSlots());
        int used = Math.min(data.getItems().size(), total);

        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("player", name);
        placeholders.put("slots_base", String.valueOf(base));
        placeholders.put("slots_bonus", String.valueOf(bonus));
        placeholders.put("slots_total", String.valueOf(total));
        placeholders.put("slots_used", String.valueOf(used));
        plugin.getMessages().send(sender, "slots-header", placeholders);
        plugin.getMessages().send(sender, "slots-base", placeholders);
        if (online != null) {
            List<Map.Entry<String, Integer>> granted = grantedBonusNodes(online);
            if (granted.isEmpty()) {
                plugin.getMessages().send(sender, "slots-bonus-none");
            } else {
                for (Map.Entry<String, Integer> entry : granted) {
                    Map<String, String> bonusPlaceholders = new HashMap<>();
                    bonusPlaceholders.put("node", entry.getKey());
                    bonusPlaceholders.put("amount", String.valueOf(entry.getValue()));
                    plugin.getMessages().send(sender, "slots-bonus-line", bonusPlaceholders);
                }
            }
        } else {
            plugin.getMessages().send(sender, "slots-bonus-saved", placeholders);
        }
        plugin.getMessages().send(sender, "slots-total", placeholders);
        plugin.getMessages().send(sender, "slots-used", placeholders);
    }

    // ---------------------------------------------------------------- overflow

    /**
     * Checks for items beyond the player's current capacity. Overflow items are
     * moved to persistent overflow storage and the player is notified.
     */
    public void handleOverflow(Player player, VaultData data, int capacity) {
        // Collect items beyond capacity
        Map<Integer, ItemStack> overflow = new HashMap<>();
        for (Map.Entry<Integer, ItemStack> entry : data.getItems().entrySet()) {
            if (entry.getKey() >= capacity) {
                overflow.put(entry.getKey(), entry.getValue());
            }
        }
        if (overflow.isEmpty()) return;

        // Remove overflow from vault data
        for (Integer key : overflow.keySet()) {
            data.getItems().remove(key);
        }

        // Merge with any existing overflow
        plugin.getStorageManager().loadOverflow(player.getUniqueId()).thenAcceptAsync(existing -> {
            Map<Integer, ItemStack> merged = new HashMap<>(existing);
            // Re-index overflow items to avoid key collisions
            int nextKey = merged.keySet().stream().mapToInt(Integer::intValue).max().orElse(-1) + 1;
            for (Map.Entry<Integer, ItemStack> entry : overflow.entrySet()) {
                merged.put(nextKey++, entry.getValue());
            }
            // Save to DB
            plugin.getStorageManager().saveOverflow(player.getUniqueId(), merged);

            // Try to give items to player inventory
            List<ItemStack> leftover = new ArrayList<>();
            for (ItemStack item : merged.values()) {
                HashMap<Integer, ItemStack> rejected = player.getInventory().addItem(item);
                if (!rejected.isEmpty()) {
                    leftover.addAll(rejected.values());
                }
            }

            if (leftover.isEmpty()) {
                // All items fit in inventory — clear overflow in DB
                plugin.getStorageManager().clearOverflow(player.getUniqueId());
                plugin.getMessages().send(player, "overflow-given");
            } else {
                // Save leftover back to overflow
                Map<Integer, ItemStack> remaining = new HashMap<>();
                int k = 0;
                for (ItemStack item : leftover) {
                    remaining.put(k++, item);
                }
                plugin.getStorageManager().saveOverflow(player.getUniqueId(), remaining);
                Map<String, String> placeholders = new HashMap<>();
                placeholders.put("count", String.valueOf(leftover.size()));
                plugin.getMessages().send(player, "overflow-partial", placeholders);
            }
        }, plugin.getStorageManager().mainThreadExecutor());
    }

    /**
     * Called on join: loads overflow and tries to give items, or sends a reminder.
     */
    public void checkOverflowReminder(Player player) {
        plugin.getStorageManager().loadOverflow(player.getUniqueId()).thenAcceptAsync(overflow -> {
            if (overflow.isEmpty()) return;
            // Try to give items
            List<ItemStack> leftover = new ArrayList<>();
            for (ItemStack item : overflow.values()) {
                HashMap<Integer, ItemStack> rejected = player.getInventory().addItem(item);
                if (!rejected.isEmpty()) {
                    leftover.addAll(rejected.values());
                }
            }
            if (leftover.isEmpty()) {
                plugin.getStorageManager().clearOverflow(player.getUniqueId());
                plugin.getMessages().send(player, "overflow-given");
            } else {
                Map<Integer, ItemStack> remaining = new HashMap<>();
                int k = 0;
                for (ItemStack item : leftover) {
                    remaining.put(k++, item);
                }
                plugin.getStorageManager().saveOverflow(player.getUniqueId(), remaining);
                Map<String, String> placeholders = new HashMap<>();
                placeholders.put("count", String.valueOf(leftover.size()));
                plugin.getMessages().send(player, "overflow-reminder", placeholders);
            }
        }, plugin.getStorageManager().mainThreadExecutor());
    }

    /**
     * /vault reclaim: manually retrieve overflow items.
     */
    public void reclaimOverflow(Player player) {
        plugin.getStorageManager().loadOverflow(player.getUniqueId()).thenAcceptAsync(overflow -> {
            if (overflow.isEmpty()) {
                plugin.getMessages().send(player, "overflow-empty");
                return;
            }
            List<ItemStack> leftover = new ArrayList<>();
            for (ItemStack item : overflow.values()) {
                HashMap<Integer, ItemStack> rejected = player.getInventory().addItem(item);
                if (!rejected.isEmpty()) {
                    leftover.addAll(rejected.values());
                }
            }
            if (leftover.isEmpty()) {
                plugin.getStorageManager().clearOverflow(player.getUniqueId());
                plugin.getMessages().send(player, "overflow-given");
            } else {
                Map<Integer, ItemStack> remaining = new HashMap<>();
                int k = 0;
                for (ItemStack item : leftover) {
                    remaining.put(k++, item);
                }
                plugin.getStorageManager().saveOverflow(player.getUniqueId(), remaining);
                Map<String, String> placeholders = new HashMap<>();
                placeholders.put("count", String.valueOf(leftover.size()));
                plugin.getMessages().send(player, "overflow-partial", placeholders);
            }
        }, plugin.getStorageManager().mainThreadExecutor());
    }

    // ------------------------------------------------------------------- clear

    public void clear(CommandSender sender, String targetName) {
        if (!sender.hasPermission("seasonvault.admin")) {
            plugin.getMessages().send(sender, "no-permission");
            return;
        }
        OfflinePlayer target = resolvePlayer(targetName);
        if (target == null) {
            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("player", targetName);
            plugin.getMessages().send(sender, "invalid-player", placeholders);
            return;
        }
        UUID uuid = target.getUniqueId();
        plugin.getStorageManager().clear(uuid).thenRunAsync(() -> {
            updateUsedSlots(uuid, 0);
            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("player", targetName);
            plugin.getMessages().send(sender, "vault-cleared", placeholders);
        }, plugin.getStorageManager().mainThreadExecutor());
    }

    // ------------------------------------------------------------------ cache

    public int getUsedSlots(UUID uuid) {
        return usedSlotsCache.getOrDefault(uuid, 0);
    }

    public void updateUsedSlots(UUID uuid, int used) {
        usedSlotsCache.put(uuid, used);
    }

    // ------------------------------------------------------------------ utils

    /**
     * Resolves a player name without ever blocking the main thread on a Mojang API
     * lookup: only online players and previously-seen players are resolved.
     */
    public OfflinePlayer resolvePlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        return Bukkit.getOfflinePlayerIfCached(name);
    }
}
