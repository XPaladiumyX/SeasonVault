package skyxnetwork.net.seasonvault.manager;

import org.bukkit.inventory.ItemStack;
import skyxnetwork.net.seasonvault.SeasonVault;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Item blacklist. Entries are canonical ids:
 * <ul>
 *   <li>vanilla:MATERIAL</li>
 *   <li>itemsadder:namespaced_id</li>
 *   <li>oraxen:id</li>
 * </ul>
 * Custom items are matched by their plugin id first (so a custom item that looks
 * like DIAMOND is NOT caught by "vanilla:DIAMOND"), vanilla items by material.
 * The list itself lives in config.yml and is edited through /vault blacklist add|remove.
 */
public final class BlacklistManager {

    private final SeasonVault plugin;
    private final Set<String> entries = new LinkedHashSet<>();

    public BlacklistManager(SeasonVault plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        entries.clear();
        entries.addAll(plugin.getConfigManager().getBlacklist());
    }

    public boolean isBlacklisted(ItemStack item) {
        return getEntryFor(item) != null;
    }

    /**
     * Returns the matching blacklist entry for an item, or null when not blacklisted.
     */
    public String getEntryFor(ItemStack item) {
        String customId = plugin.getCustomItemManager().getItemId(item);
        if (customId != null && entries.contains(customId)) {
            return customId;
        }
        String vanilla = "vanilla:" + item.getType().name();
        return entries.contains(vanilla) ? vanilla : null;
    }

    /**
     * Blacklists the item in hand. Returns false when it was already blacklisted.
     */
    public boolean add(ItemStack item) {
        String customId = plugin.getCustomItemManager().getItemId(item);
        String entry = customId != null ? customId : "vanilla:" + item.getType().name();
        if (entries.contains(entry)) return false;
        entries.add(entry);
        plugin.getConfigManager().addBlacklist(entry);
        return true;
    }

    /**
     * Removes the item in hand from the blacklist. Returns false when it was not listed.
     */
    public boolean remove(ItemStack item) {
        String entry = getEntryFor(item);
        if (entry == null) return false;
        entries.remove(entry);
        plugin.getConfigManager().removeBlacklist(entry);
        return true;
    }

    public Set<String> getEntries() {
        return Collections.unmodifiableSet(entries);
    }
}
