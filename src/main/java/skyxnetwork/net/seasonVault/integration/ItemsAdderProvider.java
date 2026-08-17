package skyxnetwork.net.seasonvault.integration;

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
 * ItemsAdder hook (soft dependency).
 *
 * <p>Everything runs through reflection against dev.lone.itemsadder.api, so this jar
 * has zero compile-time dependency on ItemsAdder and simply disables itself when the
 * plugin is absent. As a safety net, the known ItemsAdder PDC key
 * ("itemsadder" -&gt; "item_id") is read directly - this also keeps item detection
 * working if the ItemsAdder API ever changes.</p>
 */
public final class ItemsAdderProvider implements CustomItemProvider {

    private final SeasonVault plugin;
    private boolean present;

    private Method customStackByItemStack;
    private Method customStackGetNamespacedID;
    private Method customStackGetInstance;
    private Method customStackGetItemStack;
    private Method customBlockByAlreadyPlaced;
    private Method customBlockGetNamespacedID;

    public ItemsAdderProvider(SeasonVault plugin) {
        this.plugin = plugin;
        present = plugin.getServer().getPluginManager().getPlugin("ItemsAdder") != null;
        if (!present) return;
        try {
            Class<?> customStack = Class.forName("dev.lone.itemsadder.api.CustomStack");
            customStackByItemStack = customStack.getMethod("byItemStack", ItemStack.class);
            customStackGetNamespacedID = customStack.getMethod("getNamespacedID");
            customStackGetInstance = customStack.getMethod("getInstance", String.class);
            customStackGetItemStack = customStack.getMethod("getItemStack");

            Class<?> customBlock = Class.forName("dev.lone.itemsadder.api.CustomBlock");
            customBlockByAlreadyPlaced = customBlock.getMethod("byAlreadyPlaced", Block.class);
            customBlockGetNamespacedID = customBlock.getMethod("getNamespacedID");
        } catch (Throwable t) {
            present = false;
            plugin.getLogger().log(Level.WARNING, "ItemsAdder was detected but its API could not be hooked.", t);
        }
    }

    @Override
    public String getName() {
        return "itemsadder";
    }

    @Override
    public boolean isPresent() {
        return present;
    }

    @Override
    public String getItemId(ItemStack item) {
        if (!present || item == null || item.getType().isAir()) return null;
        try {
            Object customStack = customStackByItemStack.invoke(null, item);
            if (customStack == null) return null;
            Object id = customStackGetNamespacedID.invoke(customStack);
            return id == null ? null : String.valueOf(id);
        } catch (Throwable ignored) {
            // API mismatch: fall through to the PDC read below.
        }
        return readPdc(item, "itemsadder", "item_id");
    }

    @Override
    public String getBlockId(Block block) {
        if (!present || block == null) return null;
        try {
            Object customBlock = customBlockByAlreadyPlaced.invoke(null, block);
            if (customBlock == null) return null;
            Object id = customBlockGetNamespacedID.invoke(customBlock);
            return id == null ? null : String.valueOf(id);
        } catch (Throwable ignored) {
            // fall through
        }
        return readPdc(block, "itemsadder", "item_id", "block_id");
    }

    @Override
    public ItemStack buildItem(String id, int amount) {
        if (!present) return null;
        try {
            Object customStack = customStackGetInstance.invoke(null, id);
            if (customStack == null) return null;
            ItemStack item = (ItemStack) customStackGetItemStack.invoke(customStack);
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
