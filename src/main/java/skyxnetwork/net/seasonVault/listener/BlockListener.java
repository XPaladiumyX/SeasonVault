package skyxnetwork.net.seasonvault.listener;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import skyxnetwork.net.seasonvault.SeasonVault;

/**
 * Vault block interactions: right-click opens the vault (same rules as /vault),
 * breaking a bound block is prevented.
 */
public final class BlockListener implements Listener {

    private final SeasonVault plugin;

    public BlockListener(SeasonVault plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        // Ignore the off-hand to avoid double-triggering.
        if (event.getHand() != EquipmentSlot.HAND) return;
        Block block = event.getClickedBlock();
        if (block == null) return;
        if (!plugin.getBlockManager().isVaultBlock(block)) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        plugin.getVaultManager().openOwn(player);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!plugin.getBlockManager().isVaultBlock(block)) return;
        event.setCancelled(true);
        plugin.getMessages().send(event.getPlayer(), "block-cannot-break");
    }
}
