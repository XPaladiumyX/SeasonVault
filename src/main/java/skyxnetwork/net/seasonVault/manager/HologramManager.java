package skyxnetwork.net.seasonvault.manager;

import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import skyxnetwork.net.seasonvault.SeasonVault;
import skyxnetwork.net.seasonvault.hologram.BuiltinHologram;
import skyxnetwork.net.seasonvault.hologram.DecentHologramsHologram;
import skyxnetwork.net.seasonvault.hologram.Hologram;
import skyxnetwork.net.seasonvault.util.TextUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * Factory for vault-block holograms. Supports the built-in armor-stand engine
 * (default, zero dependencies) and DecentHolograms when configured AND installed.
 */
public final class HologramManager {

    private final SeasonVault plugin;
    private boolean decentWarned;

    public HologramManager(SeasonVault plugin) {
        this.plugin = plugin;
    }

    /**
     * Creates a hologram above the given block, or null when disabled/empty.
     */
    public Hologram create(Location blockLocation) {
        var cfg = plugin.getConfigManager();
        if (!cfg.isVaultBlockHologramEnabled()) return null;
        List<String> lines = cfg.getVaultBlockHologramLines();
        if (lines.isEmpty() || blockLocation == null || blockLocation.getWorld() == null) return null;

        String engine = cfg.getVaultBlockHologramEngine();
        if ("DECENTHOLOGRAMS".equalsIgnoreCase(engine)) {
            if (plugin.getServer().getPluginManager().getPlugin("DecentHolograms") == null) {
                if (!decentWarned) {
                    plugin.getLogger().warning("hologram.engine is DECENTHOLOGRAMS but the plugin is not installed; "
                            + "falling back to BUILTIN holograms.");
                    decentWarned = true;
                }
            } else {
                try {
                    return new DecentHologramsHologram(blockLocation, lines);
                } catch (Throwable t) {
                    if (!decentWarned) {
                        plugin.getLogger().warning("DecentHolograms hook failed; falling back to BUILTIN holograms.");
                        decentWarned = true;
                    }
                }
            }
        }

        List<Component> components = new ArrayList<>();
        for (String line : lines) {
            components.add(TextUtil.parse(line));
        }
        return new BuiltinHologram(blockLocation, components, cfg.getVaultBlockHologramLineHeight());
    }
}
