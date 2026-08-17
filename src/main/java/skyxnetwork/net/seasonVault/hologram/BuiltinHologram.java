package skyxnetwork.net.seasonvault.hologram;

import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;

import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight built-in hologram rendered with invisible marker armor stands.
 *
 * <p>Armor stands (including marker + custom name) are plain Bukkit API available
 * on every version from 1.20.1 to 1.26.x, so this needs no NMS and no external
 * hologram plugin. Stands are NOT persistent: they are never saved into the world
 * files (no ghost duplicates after restarts) - the plugin respawns them on enable.</p>
 */
public final class BuiltinHologram implements Hologram {

    private final List<ArmorStand> stands = new ArrayList<>();

    /**
     * @param blockLocation the vault block location (block coordinates)
     * @param lines         parsed components, first entry = top line
     * @param lineHeight    vertical spacing between lines
     */
    public BuiltinHologram(Location blockLocation, List<Component> lines, double lineHeight) {
        World world = blockLocation.getWorld();
        if (world == null || lines.isEmpty()) return;
        Location base = blockLocation.clone().add(0.5, 1.05, 0.5);
        for (int i = 0; i < lines.size(); i++) {
            final int lineIndex = i;
            Location location = base.clone().add(0, (lines.size() - 1 - lineIndex) * lineHeight, 0);
            ArmorStand stand = world.spawn(location, ArmorStand.class, armorStand -> {
                armorStand.setVisible(false);
                armorStand.setGravity(false);
                armorStand.setMarker(true);
                armorStand.setBasePlate(false);
                armorStand.setInvulnerable(true);
                armorStand.setPersistent(false);
                armorStand.customName(lines.get(lineIndex));
                armorStand.setCustomNameVisible(true);
            });
            stands.add(stand);
        }
    }

    @Override
    public void delete() {
        for (ArmorStand stand : stands) {
            stand.remove();
        }
        stands.clear();
    }
}
