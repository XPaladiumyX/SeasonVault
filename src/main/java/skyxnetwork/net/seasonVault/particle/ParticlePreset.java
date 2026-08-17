package skyxnetwork.net.seasonvault.particle;

import org.bukkit.Material;
import org.bukkit.Particle;
import skyxnetwork.net.seasonvault.config.ConfigManager;
import skyxnetwork.net.seasonvault.util.ParticleUtil;

import java.util.Collections;
import java.util.List;

/**
 * A named particle preset: display name, GUI icon and one or more layers.
 * Presets are loaded from the particles/ folder (plus the built-in "simple"
 * preset which mirrors the legacy config.yml settings).
 */
public final class ParticlePreset {

    private final String displayName;
    private final Material icon;
    private final List<ParticleLayer> layers;

    public ParticlePreset(String displayName, Material icon, List<ParticleLayer> layers) {
        this.displayName = displayName;
        this.icon = icon;
        this.layers = layers;
    }

    /**
     * The built-in "simple" preset: the legacy random-jitter effect driven by the
     * vault-block.particle section of config.yml.
     */
    public static ParticlePreset simple(ConfigManager config) {
        Particle particle = ParticleUtil.resolve(config.getVaultBlockParticleType());
        if (particle == null) {
            particle = Particle.FLAME;
        }
        double radius = Math.max(config.getVaultBlockParticleOffsetX(), config.getVaultBlockParticleOffsetZ());
        int count = Math.max(1, config.getVaultBlockParticleCount());
        ParticleLayer layer = new ParticleLayer(ParticleShape.SIMPLE, particle, null, count, count,
                radius, config.getVaultBlockParticleOffsetY(), 0.3,
                config.getVaultBlockParticleExtra(), null);
        return new ParticlePreset("<gray>Simple <dark_gray>(config.yml)</dark_gray>",
                Material.BLAZE_POWDER, Collections.singletonList(layer));
    }

    /** Raw MiniMessage display name. */
    public String getDisplayName() {
        return displayName;
    }

    public Material getIcon() {
        return icon;
    }

    public List<ParticleLayer> getLayers() {
        return layers;
    }
}
