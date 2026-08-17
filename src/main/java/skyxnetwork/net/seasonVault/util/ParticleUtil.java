package skyxnetwork.net.seasonvault.util;

import org.bukkit.Particle;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Version-safe particle name resolution.
 *
 * <p>Paper 1.21.4 REMOVED several legacy Particle constants (REDSTONE, ENCHANTMENT_TABLE,
 * SMOKE_NORMAL, ...) in favor of new names (DUST, ENCHANT, SMOKE, ...). Since we compile
 * against 1.20.1 (where only the old constants exist) we can never reference the new
 * names directly - everything is resolved by name at runtime with bidirectional
 * aliases, so presets work unchanged on every version from 1.20.1 to 1.26.x.</p>
 */
public final class ParticleUtil {

    private static final Map<String, String> ALIASES = new HashMap<>();

    static {
        alias("REDSTONE", "DUST");
        alias("ENCHANTMENT_TABLE", "ENCHANT");
        alias("SMOKE_NORMAL", "SMOKE");
        alias("SMOKE_LARGE", "LARGE_SMOKE");
        alias("SPELL", "EFFECT");
        alias("SPELL_MOB", "ENTITY_EFFECT");
        alias("SPELL_INSTANT", "INSTANT_EFFECT");
        alias("SPELL_WITCH", "WITCH");
        alias("SUSPENDED", "UNDERWATER");
        alias("SUSPENDED_DEPTH", "UNDERWATER");
    }

    private ParticleUtil() {
    }

    private static void alias(String oldName, String newName) {
        ALIASES.put(oldName, newName);
        ALIASES.put(newName, oldName);
    }

    /**
     * Resolves a particle by name, trying the exact name first and then the
     * version alias. Returns null for unknown names.
     */
    public static Particle resolve(String name) {
        if (name == null || name.isEmpty()) return null;
        String upper = name.toUpperCase(Locale.ROOT);
        try {
            return Particle.valueOf(upper);
        } catch (IllegalArgumentException exactNotFound) {
            String alias = ALIASES.get(upper);
            if (alias == null) return null;
            try {
                return Particle.valueOf(alias);
            } catch (IllegalArgumentException aliasNotFound) {
                return null;
            }
        }
    }

    /**
     * Whether the resolved particle is the colored-dust particle (REDSTONE on
     * old versions, DUST on 1.21.4+). DustOptions is the data type of both.
     */
    public static boolean isDust(Particle particle) {
        if (particle == null) return false;
        String name = particle.name();
        return name.equals("REDSTONE") || name.equals("DUST");
    }
}
