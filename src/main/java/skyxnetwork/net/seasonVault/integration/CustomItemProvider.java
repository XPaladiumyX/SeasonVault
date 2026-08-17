package skyxnetwork.net.seasonvault.integration;

import org.bukkit.block.Block;
import org.bukkit.inventory.ItemStack;

/**
 * Abstraction over custom-item plugins (ItemsAdder, Oraxen).
 * All implementations use reflection against the plugin APIs (soft dependencies),
 * with PersistentDataContainer reads as a fallback.
 */
public interface CustomItemProvider {

    /** Canonical prefix used in blacklist entries and block bindings, e.g. "itemsadder". */
    String getName();

    boolean isPresent();

    /** The custom id of an item, or null when it is not one of this provider's items. */
    String getItemId(ItemStack item);

    /** The custom id of a placed block, or null when it is not one of this provider's blocks. */
    String getBlockId(Block block);

    /** Builds a custom item by id (used for decorative GUI items), or null when unknown. */
    ItemStack buildItem(String id, int amount);
}
