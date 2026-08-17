package skyxnetwork.net.seasonvault.integration;

import org.bukkit.block.Block;
import org.bukkit.inventory.ItemStack;
import skyxnetwork.net.seasonvault.SeasonVault;

import java.util.ArrayList;
import java.util.List;

/**
 * Registry of custom-item providers. Detection order matters: ItemsAdder is
 * consulted first, then Oraxen. Returns canonical ids ("itemsadder:...",
 * "oraxen:...") that are stored in blacklist entries and block bindings.
 */
public final class CustomItemManager {

    private final SeasonVault plugin;
    private final List<CustomItemProvider> providers = new ArrayList<>();

    public CustomItemManager(SeasonVault plugin) {
        this.plugin = plugin;
    }

    public void init() {
        providers.add(new ItemsAdderProvider(plugin));
        providers.add(new OraxenProvider(plugin));
    }

    /**
     * Canonical custom id of an item, or null for plain vanilla items.
     */
    public String getItemId(ItemStack item) {
        for (CustomItemProvider provider : providers) {
            if (!provider.isPresent()) continue;
            String id = provider.getItemId(item);
            if (id != null && !id.isEmpty()) {
                return provider.getName() + ":" + id;
            }
        }
        return null;
    }

    /**
     * Canonical custom id of a placed block, or null for plain vanilla blocks.
     */
    public String getBlockId(Block block) {
        for (CustomItemProvider provider : providers) {
            if (!provider.isPresent()) continue;
            String id = provider.getBlockId(block);
            if (id != null && !id.isEmpty()) {
                return provider.getName() + ":" + id;
            }
        }
        return null;
    }

    /**
     * Builds an item from a canonical id ("itemsadder:ruby:ruby", "oraxen:emerald"),
     * or null when the provider or item does not exist. Used for decorative GUI items.
     */
    public ItemStack buildItem(String fullId, int amount) {
        int separator = fullId.indexOf(':');
        if (separator <= 0) return null;
        String prefix = fullId.substring(0, separator);
        String id = fullId.substring(separator + 1);
        for (CustomItemProvider provider : providers) {
            if (provider.getName().equalsIgnoreCase(prefix) && provider.isPresent()) {
                ItemStack item = provider.buildItem(id, amount);
                if (item != null) return item;
            }
        }
        return null;
    }

    public boolean hasProvider(String prefix) {
        for (CustomItemProvider provider : providers) {
            if (provider.getName().equalsIgnoreCase(prefix)) return provider.isPresent();
        }
        return false;
    }
}
