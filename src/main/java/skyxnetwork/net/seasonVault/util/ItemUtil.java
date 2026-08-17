package skyxnetwork.net.seasonvault.util;

import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Small helpers to build human-readable item descriptions (logs, messages).
 */
public final class ItemUtil {

    private ItemUtil() {
    }

    /**
     * Describes an item for logs and messages, e.g.
     * "DIAMOND x64 [Special Pickaxe]" or "itemsadder:ruby:ruby (DIAMOND) x1".
     *
     * @param customId canonical custom id ("itemsadder:..." / "oraxen:..."), may be null
     */
    public static String describe(ItemStack item, String customId) {
        if (item == null) return "none";
        StringBuilder sb = new StringBuilder();
        if (customId != null && !customId.isEmpty()) {
            sb.append(customId).append(" (").append(item.getType().name()).append(")");
        } else {
            sb.append(item.getType().name());
        }
        sb.append(" x").append(item.getAmount());
        ItemMeta meta = item.hasItemMeta() ? item.getItemMeta() : null;
        if (meta != null && meta.hasDisplayName()) {
            sb.append(" [").append(TextUtil.toLegacy(meta.displayName())).append("]");
        }
        return sb.toString();
    }
}
