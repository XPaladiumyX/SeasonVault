package skyxnetwork.net.seasonvault.listener;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import skyxnetwork.net.seasonvault.SeasonVault;

/**
 * Saves any open vault session when a player quits. (The close handler also runs
 * on InventoryCloseEvent; the session map makes both calls idempotent.)
 */
public final class PlayerListener implements Listener {

    private final SeasonVault plugin;

    public PlayerListener(SeasonVault plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        plugin.getGuiManager().handleClose(event.getPlayer());
    }
}
