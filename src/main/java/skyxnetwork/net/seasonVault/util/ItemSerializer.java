package skyxnetwork.net.seasonvault.util;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Serializes whole vaults (slot -&gt; ItemStack maps) into a single Base64 string
 * for database storage.
 *
 * <p>We deliberately use Bukkit's built-in {@link ItemStack} ConfigurationSerialization
 * instead of NMS NBT code: it is 100% version-agnostic (1.20.1 - 1.26.x) and preserves
 * everything relevant, including the PersistentDataContainer ("public-bukkit-values"
 * inside the meta map). ItemsAdder and Oraxen store their item ids in the PDC, so
 * custom items round-trip perfectly. Note: raw NBT that lives OUTSIDE the PDC cannot
 * survive this (or any non-NMS) serialization - this is a deliberate trade-off to keep
 * the plugin compatible across every supported version without reflection hacks.</p>
 */
public final class ItemSerializer {

    private ItemSerializer() {
    }

    public static String serializeVault(Map<Integer, ItemStack> items) {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<Integer, ItemStack> entry : items.entrySet()) {
            ItemStack item = entry.getValue();
            if (item != null && !item.getType().isAir()) {
                yaml.set("slots." + entry.getKey(), item);
            }
        }
        return Base64.getEncoder().encodeToString(yaml.saveToString().getBytes(StandardCharsets.UTF_8));
    }

    public static Map<Integer, ItemStack> deserializeVault(String encoded) {
        Map<Integer, ItemStack> items = new HashMap<>();
        if (encoded == null || encoded.isEmpty()) return items;
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8));
            ConfigurationSection slots = yaml.getConfigurationSection("slots");
            if (slots == null) return items;
            for (String key : slots.getKeys(false)) {
                try {
                    ItemStack item = yaml.getItemStack("slots." + key);
                    // Items whose material no longer exists (e.g. removed by a plugin
                    // update) are silently skipped instead of breaking the whole vault.
                    if (item != null && !item.getType().isAir()) {
                        items.put(Integer.parseInt(key), item);
                    }
                } catch (Exception ignored) {
                    // Skip unreadable slots, keep the rest of the vault intact.
                }
            }
        } catch (Exception ignored) {
            // Corrupted payload: return the empty map rather than crashing.
        }
        return items;
    }
}
