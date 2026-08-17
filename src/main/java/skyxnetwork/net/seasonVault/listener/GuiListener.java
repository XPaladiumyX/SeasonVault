package skyxnetwork.net.seasonvault.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import skyxnetwork.net.seasonvault.SeasonVault;

/**
 * Routes GUI interactions to the {@link skyxnetwork.net.seasonvault.manager.VaultGuiManager}.
 */
public final class GuiListener implements Listener {

    private final SeasonVault plugin;

    public GuiListener(SeasonVault plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        if (!plugin.getGuiManager().handleClick(event)) {
            plugin.getBlockManager().handlePresetGuiClick(event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        if (!plugin.getGuiManager().isSession(player.getUniqueId())
                && !plugin.getBlockManager().isPresetGui(player.getUniqueId())) {
            return;
        }
        // Cancel the whole drag when it touches the vault or preset GUI: decorative
        // filler items must never leave the interface.
        for (int rawSlot : event.getRawSlots()) {
            if (plugin.getGuiManager().handleDrag(rawSlot, top)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        plugin.getGuiManager().handleClose(player);
        plugin.getBlockManager().handlePresetGuiClose(player);
    }
}
