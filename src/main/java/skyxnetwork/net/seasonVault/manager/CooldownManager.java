package skyxnetwork.net.seasonvault.manager;

import skyxnetwork.net.seasonvault.SeasonVault;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Tracks the cooldown between vault opens.
 *
 * <p>A hardcoded base cooldown of 1 second is ALWAYS active on every vault open
 * (anti-spam/anti-exploit), on purpose not configurable off. An optional extra
 * cooldown from config.yml is added on top of it. Admin inspections of another
 * player's vault never consume a cooldown.</p>
 */
public final class CooldownManager {

    /** Hardcoded, always-active anti-spam cooldown. */
    public static final long BASE_COOLDOWN_MILLIS = 1_000L;

    private final SeasonVault plugin;
    private final Map<UUID, Long> lastOpen = new HashMap<>();

    public CooldownManager(SeasonVault plugin) {
        this.plugin = plugin;
    }

    public boolean canOpen(UUID uuid) {
        long last = lastOpen.getOrDefault(uuid, 0L);
        return System.currentTimeMillis() - last >= totalCooldownMillis();
    }

    public long getRemainingMillis(UUID uuid) {
        long remaining = totalCooldownMillis() - (System.currentTimeMillis() - lastOpen.getOrDefault(uuid, 0L));
        return Math.max(0L, remaining);
    }

    public long getRemainingSeconds(UUID uuid) {
        return (long) Math.ceil(getRemainingMillis(uuid) / 1000.0);
    }

    public void markOpen(UUID uuid) {
        lastOpen.put(uuid, System.currentTimeMillis());
    }

    private long totalCooldownMillis() {
        long extra = 0L;
        if (plugin.getConfigManager().isExtraCooldownEnabled()) {
            extra = plugin.getConfigManager().getExtraCooldownSeconds() * 1000L;
        }
        return BASE_COOLDOWN_MILLIS + extra;
    }
}
