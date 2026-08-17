package skyxnetwork.net.seasonvault.listener;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import skyxnetwork.net.seasonvault.SeasonVault;

/**
 * Saves any open vault session when a player quits, and checks for overflow
 * items on join.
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

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (event.getPlayer().isOnline()) {
                plugin.getVaultManager().checkOverflowReminder(event.getPlayer());
            }
        }, 60L); // 3 second delay to let the player fully load
    }
}
