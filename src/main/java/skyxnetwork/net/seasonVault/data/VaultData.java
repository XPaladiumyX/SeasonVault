package skyxnetwork.net.seasonvault.data;

import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * In-memory representation of a player's vault.
 */
public final class VaultData {

    private final Map<Integer, ItemStack> items = new HashMap<>();
    private int bonusSlots;

    public Map<Integer, ItemStack> getItems() {
        return items;
    }

    /**
     * Snapshot of the bonus slots at the last save, used to compute capacity
     * for offline players (their permissions cannot be queried).
     */
    public int getBonusSlots() {
        return bonusSlots;
    }

    public void setBonusSlots(int bonusSlots) {
        this.bonusSlots = bonusSlots;
    }
}
