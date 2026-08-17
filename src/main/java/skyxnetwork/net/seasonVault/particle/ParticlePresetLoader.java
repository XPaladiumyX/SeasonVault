package skyxnetwork.net.seasonvault.particle;

import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.configuration.file.YamlConfiguration;
import skyxnetwork.net.seasonvault.SeasonVault;
import skyxnetwork.net.seasonvault.util.ParticleUtil;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Level;

/**
 * Loads particle presets from /plugins/SeasonVault/particles/ (one YAML file per
 * preset). Bundled presets are copied there on first boot; admins can edit them
 * or add their own files and /vault reload picks them up.
 */
public final class ParticlePresetLoader {

    /** Preset file names bundled inside the jar. */
    private static final String[] BUNDLED = {
            "flame", "orbit", "double-orbit", "spiral", "dragon", "heart", "shield",
            "dna", "vortex", "galaxy", "pulse", "crown", "aura"
    };

    private final SeasonVault plugin;
    private final TreeMap<String, ParticlePreset> presets =
            new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

    public ParticlePresetLoader(SeasonVault plugin) {
        this.plugin = plugin;
    }

    /**
     * Copies bundled presets on first run and (re)parses the particles/ folder.
     */
    public void load() {
        presets.clear();
        File directory = new File(plugin.getDataFolder(), "particles");
        directory.mkdirs();
        for (String name : BUNDLED) {
            File file = new File(directory, name + ".yml");
            if (!file.exists()) {
                plugin.saveResource("particles/" + name + ".yml", false);
            }
        }
        File[] files = directory.listFiles((dir, fileName) -> fileName.endsWith(".yml"));
        if (files == null) return;
        for (File file : files) {
            String name = file.getName().substring(0, file.getName().length() - 4);
            ParticlePreset preset = parse(file, name);
            if (preset != null) {
                presets.put(name, preset);
            }
        }
    }

    /**
     * @param name file name without extension, or "simple" for the built-in legacy preset
     */
    public ParticlePreset get(String name) {
        if (name == null || name.isEmpty()) return null;
        if (name.equalsIgnoreCase("simple")) {
            return ParticlePreset.simple(plugin.getConfigManager());
        }
        return presets.get(name);
    }

    /**
     * Names of the file-based presets only (sorted, case-insensitive).
     */
    public List<String> getNames() {
        return new ArrayList<>(presets.keySet());
    }

    private ParticlePreset parse(File file, String fallbackName) {
        try {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            String name = yaml.getString("name", fallbackName);
            Material icon = parseEnum(Material.class, yaml.getString("icon"), Material.BLAZE_POWDER);
            List<ParticleLayer> layers = new ArrayList<>();
            for (Map<?, ?> raw : yaml.getMapList("layers")) {
                ParticleLayer layer = parseLayer(raw, file.getName());
                if (layer != null) {
                    layers.add(layer);
                }
            }
            if (layers.isEmpty()) {
                plugin.getLogger().log(Level.WARNING, "Particle preset '" + file.getName()
                        + "' has no valid layers and was skipped.");
                return null;
            }
            return new ParticlePreset(name, icon, layers);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Failed to parse particle preset '" + file.getName() + "'.", e);
            return null;
        }
    }

    private ParticleLayer parseLayer(Map<?, ?> map, String fileName) {
        ParticleShape shape = parseEnum(ParticleShape.class, string(map, "shape"), null);
        // Particle names are resolved through ParticleUtil so presets survive the
        // 1.21.4+ particle renames (REDSTONE -> DUST, ENCHANTMENT_TABLE -> ENCHANT, ...).
        Particle particle = ParticleUtil.resolve(string(map, "particle"));
        if (shape == null || particle == null) {
            plugin.getLogger().log(Level.WARNING, "Particle preset '" + fileName
                    + "': a layer has an invalid shape or particle and was skipped.");
            return null;
        }
        int count = intOf(map, "count", 12);
        // Default budget: roughly a third of the shape per tick (smooth, low spam).
        int perTick = intOf(map, "per-tick", Math.max(1, (count + 2) / 3));
        double radius = doubleOf(map, "radius", 0.8);
        double height = doubleOf(map, "height", 0.4);
        double speed = doubleOf(map, "speed", 0.08);
        double extra = doubleOf(map, "extra", 0.0);
        Particle headParticle = ParticleUtil.resolve(string(map, "head-particle"));

        Particle.DustOptions dustOptions = null;
        String colorHex = string(map, "color");
        if (colorHex != null && !colorHex.isEmpty() && ParticleUtil.isDust(particle)) {
            // Colored dust works on every version: DustOptions is the data class of
            // both REDSTONE (<= 1.21.3) and DUST (1.21.4+).
            Color color = parseColor(colorHex, Color.RED);
            dustOptions = new Particle.DustOptions(color, Math.max(0.1f, (float) extra));
        }
        return new ParticleLayer(shape, particle, headParticle, count, perTick, radius, height,
                speed, extra, dustOptions);
    }

    private Color parseColor(String hex, Color fallback) {
        try {
            String cleaned = hex.startsWith("#") ? hex.substring(1) : hex;
            int rgb = Integer.parseInt(cleaned, 16);
            return Color.fromRGB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String string(Map<?, ?> map, String key) {
        Object value = map.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private static int intOf(Map<?, ?> map, String key, int fallback) {
        try {
            String value = string(map, key);
            return value == null ? fallback : Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static double doubleOf(Map<?, ?> map, String key, double fallback) {
        try {
            String value = string(map, key);
            return value == null ? fallback : Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String name, E fallback) {
        if (name == null || name.isEmpty()) return fallback;
        try {
            return Enum.valueOf(type, name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
