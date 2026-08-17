package skyxnetwork.net.seasonvault.particle;

import org.bukkit.World;
import skyxnetwork.net.seasonvault.SeasonVault;

import java.util.HashSet;
import java.util.Set;

/**
 * Drives the animated particles of every vault block.
 *
 * <p>The engine keeps a global tick counter that advances once per scheduler run
 * (interval from config: vault-block.particle.interval-ticks). Each block adds a
 * per-block phase offset derived from its coordinates, so adjacent vaults do not
 * animate in lockstep. Rendering only happens in loaded chunks.</p>
 */
public final class ParticleEngine {

    private final SeasonVault plugin;
    private final ParticlePresetLoader loader;
    private final Set<String> warnedPresets = new HashSet<>();
    private long tick;

    public ParticleEngine(SeasonVault plugin, ParticlePresetLoader loader) {
        this.plugin = plugin;
        this.loader = loader;
    }

    public void advance() {
        tick++;
    }

    public void render(World world, int x, int y, int z, String presetName) {
        if (world == null || !world.isChunkLoaded(x >> 4, z >> 4)) return;
        ParticlePreset preset = resolve(presetName);
        if (preset == null || preset.getLayers().isEmpty()) return;
        long time = tick + phaseOffset(x, y, z);
        double cx = x + 0.5;
        double cy = y + 0.5;
        double cz = z + 0.5;
        for (ParticleLayer layer : preset.getLayers()) {
            layer.getShape().render(world, cx, cy, cz, layer, time);
        }
    }

    /**
     * Resolves a block's preset: null/"default" falls back to the config
     * default-preset, which may itself name "simple" or a preset file.
     */
    public ParticlePreset resolve(String presetName) {
        String name = presetName;
        if (name == null || name.isEmpty() || name.equalsIgnoreCase("default")) {
            name = plugin.getConfigManager().getVaultBlockDefaultPreset();
        }
        ParticlePreset preset = loader.get(name);
        if (preset == null && warnedPresets.add(name)) {
            plugin.getLogger().warning("Unknown particle preset '" + name
                    + "'. Check the particles/ folder and vault-block.particle.default-preset in config.yml.");
        }
        return preset;
    }

    private long phaseOffset(int x, int y, int z) {
        return Math.abs(x * 31 + y * 17 + z * 7) % 100;
    }
}
