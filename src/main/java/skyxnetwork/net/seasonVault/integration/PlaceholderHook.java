package skyxnetwork.net.seasonvault.integration;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;
import skyxnetwork.net.seasonvault.SeasonVault;

import java.util.Locale;

/**
 * PlaceholderAPI expansion (soft dependency).
 *
 * <p>Placeholders must resolve synchronously, so "slots_used" comes from the
 * plugin's in-memory cache (updated whenever a vault is loaded or saved) instead
 * of hitting the database. Slot totals are computed from permissions directly.</p>
 *
 * <p>Placeholders:</p>
 * <ul>
 *   <li>%seasonvault_slots_used%</li>
 *   <li>%seasonvault_slots_total%</li>
 *   <li>%seasonvault_slots_bonus%</li>
 *   <li>%seasonvault_slots_base%</li>
 *   <li>%seasonvault_cooldown% - remaining seconds</li>
 * </ul>
 */
public final class PlaceholderHook extends PlaceholderExpansion {

    private final SeasonVault plugin;

    public PlaceholderHook(SeasonVault plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getIdentifier() {
        return "seasonvault";
    }

    @Override
    public String getAuthor() {
        return "XPaladiumyX";
    }

    // getDescription is deprecated by modern Paper API snapshots in favor of
    // getPluginMeta, which does not exist on 1.20.1 server builds (the oldest
    // runtime we support), so the old method is kept on purpose.
    @Override
    @SuppressWarnings("deprecation")
    public String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public boolean canRegister() {
        return true;
    }

    @Override
    public String onPlaceholderRequest(Player player, String params) {
        if (player == null) return "";
        switch (params.toLowerCase(Locale.ROOT)) {
            case "slots_used":
                return String.valueOf(plugin.getVaultManager().getUsedSlots(player.getUniqueId()));
            case "slots_total": {
                int base = plugin.getConfigManager().getDefaultSlots();
                int bonus = plugin.getVaultManager().computeBonusSlots(player);
                int total = Math.min(base + bonus, plugin.getConfigManager().getMaxSlots());
                return String.valueOf(total);
            }
            case "slots_bonus":
                return String.valueOf(plugin.getVaultManager().computeBonusSlots(player));
            case "slots_base":
                return String.valueOf(plugin.getConfigManager().getDefaultSlots());
            case "cooldown":
                return String.valueOf(plugin.getCooldownManager().getRemainingSeconds(player.getUniqueId()));
            default:
                return null;
        }
    }

    public void registerHook() {
        if (plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI") == null) return;
        if (!register()) {
            plugin.getLogger().warning("Failed to register the PlaceholderAPI expansion.");
        }
    }

    public void unregisterHook() {
        unregister();
    }
}
