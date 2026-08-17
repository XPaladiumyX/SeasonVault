package skyxnetwork.net.seasonvault.integration;

import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import skyxnetwork.net.seasonvault.SeasonVault;

import java.lang.reflect.Method;
import java.util.logging.Level;

/**
 * Oraxen hook (soft dependency).
 *
 * <p>Same reflection strategy as {@link ItemsAdderProvider}: zero compile-time
 * dependency, graceful degradation. Oraxen stores its item id under the PDC key
 * ("oraxen" -&gt; "id"), which is used as fallback detection.</p>
 */
public final class OraxenProvider implements CustomItemProvider {

    private final SeasonVault plugin;
    private boolean present;

    private Method itemsGetIdByItem;
    private Method itemsGetItemById;
    private Method itemBuilderBuild;
    private Method blocksGetOraxenBlock;

    public OraxenProvider(SeasonVault plugin) {
        this.plugin = plugin;
        present = plugin.getServer().getPluginManager().getPlugin("Oraxen") != null;
        if (!present) return;
        try {
            Class<?> oraxenItems = Class.forName("io.th0rgal.oraxen.api.OraxenItems");
            itemsGetIdByItem = oraxenItems.getMethod("getIdByItem", ItemStack.class);
            itemsGetItemById = oraxenItems.getMethod("getItemById", String.class);

            Class<?> itemBuilder = Class.forName("io.th0rgal.oraxen.items.ItemBuilder");
            itemBuilderBuild = itemBuilder.getMethod("build");

            Class<?> oraxenBlocks = Class.forName("io.th0rgal.oraxen.api.OraxenBlocks");
            blocksGetOraxenBlock = oraxenBlocks.getMethod("getOraxenBlock", Location.class);
        } catch (Throwable t) {
            present = false;
            plugin.getLogger().log(Level.WARNING, "Oraxen was detected but its API could not be hooked.", t);
        }
    }

    @Override
    public String getName() {
        return "oraxen";
    }

    @Override
    public boolean isPresent() {
        return present;
    }

    @Override
    public String getItemId(ItemStack item) {
        if (!present || item == null || item.getType().isAir()) return null;
        try {
            Object id = itemsGetIdByItem.invoke(null, item);
            return id == null ? null : String.valueOf(id);
        } catch (Throwable ignored) {
            // fall through to PDC
        }
        return readPdc(item, "oraxen", "id");
    }

    @Override
    public String getBlockId(Block block) {
        if (!present || block == null) return null;
        try {
            Object id = blocksGetOraxenBlock.invoke(null, block.getLocation());
            return id == null ? null : String.valueOf(id);
        } catch (Throwable ignored) {
            // fall through to PDC
        }
        return readPdc(block, "oraxen", "id");
    }

    @Override
    public ItemStack buildItem(String id, int amount) {
        if (!present) return null;
        try {
            Object builder = itemsGetItemById.invoke(null, id);
            if (builder == null) return null;
            ItemStack item = (ItemStack) itemBuilderBuild.invoke(builder);
            item = item.clone();
            item.setAmount(Math.max(1, amount));
            return item;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private String readPdc(ItemStack item, String namespace, String... keys) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        return readPdc(meta.getPersistentDataContainer(), namespace, keys);
    }

    private String readPdc(Block block, String namespace, String... keys) {
        if (block == null || !(block.getState() instanceof TileState tileState)) return null;
        return readPdc(tileState.getPersistentDataContainer(), namespace, keys);
    }

    private String readPdc(PersistentDataContainer container, String namespace, String... keys) {
        for (String key : keys) {
            String value = container.get(new NamespacedKey(namespace, key), PersistentDataType.STRING);
            if (value != null && !value.isEmpty()) return value;
        }
        return null;
    }
}
