package skyxnetwork.net.seasonvault.particle;

import org.bukkit.Particle;
import org.bukkit.World;
import skyxnetwork.net.seasonvault.util.ParticleUtil;

/**
 * Parametric particle shapes rendered around a vault block center.
 *
 * <p>Every shape is a pure function of the layer parameters and an ever-advancing
 * time value (tick counter + per-block phase offset). To keep the per-second
 * particle budget low, each layer only draws {@code per-tick} points of its shape
 * every engine tick and cycles through the remaining points over the following
 * ticks - the moving gaps are invisible thanks to the natural particle trails.
 * All math uses only the stable Bukkit spawnParticle API - nothing version-locked.</p>
 */
public enum ParticleShape {

    /** Legacy config.yml behavior: random jitter inside a box around the block. */
    SIMPLE,
    /** Rising, swirling embers above the block (fire). */
    FLAME,
    /** A single halo orbiting the block. */
    ORBIT,
    /** Two counter-rotating halos at slightly different heights. */
    DOUBLE_ORBIT,
    /** A rotating helix climbing around the block. */
    SPIRAL,
    /** A double helix (two strands). */
    DNA,
    /** An upward tornado with shrinking radius. */
    VORTEX,
    /** A slowly rotating galaxy disk with spiral arms. */
    GALAXY,
    /** A flying dragon: undulating body, head and a short fire breath. */
    DRAGON,
    /** A floating heart rotating around the block. */
    HEART,
    /** An expanding ring that loops (radar pulse). */
    PULSE,
    /** A zig-zag crown (spikes) above the block. */
    CROWN,
    /** Twinkling particles floating in a sphere (position changes every 10 ticks). */
    AURA,
    /** A rotating wireframe sphere cage around the block (fits a wall-embedded block). */
    SHIELD;

    private static final double TWO_PI = Math.PI * 2;

    public void render(World world, double cx, double cy, double cz, ParticleLayer layer, long time) {
        int count = layer.getCount();
        if (count <= 0) return;
        double r = layer.getRadius();
        double h = layer.getHeight();
        double speed = layer.getSpeed();
        switch (this) {
            case SIMPLE:
                for (int i : indices(layer, time)) {
                    double x = cx + (pseudo(i, time * 3) - 0.5) * 2 * r;
                    double y = cy + (pseudo(i + 7, time * 3) - 0.5) * 2 * h;
                    double z = cz + (pseudo(i + 13, time * 3) - 0.5) * 2 * r;
                    spawn(world, layer, x, y, z, null);
                }
                break;
            case FLAME:
                for (int i : indices(layer, time)) {
                    double f = frac(time * speed * 0.03 + i / (double) count);
                    double angle = time * speed * 0.6 + i * TWO_PI / count;
                    double x = cx + Math.cos(angle) * 0.08 + (pseudo(i, time) - 0.5) * 0.08;
                    double z = cz + Math.sin(angle) * 0.08 + (pseudo(i + 5, time) - 0.5) * 0.08;
                    double y = cy + 0.05 + f * h * 1.6;
                    spawn(world, layer, x, y, z, null);
                }
                break;
            case ORBIT:
                for (int i : indices(layer, time)) {
                    double angle = i * TWO_PI / count + time * speed;
                    spawn(world, layer, cx + Math.cos(angle) * r, cy + h, cz + Math.sin(angle) * r, null);
                }
                break;
            case DOUBLE_ORBIT:
                for (int i : indices(layer, time)) {
                    double direction = i % 2 == 0 ? 1 : -1;
                    double angle = i * TWO_PI / count + direction * time * speed;
                    double y = cy + h + (i % 2) * 0.1;
                    spawn(world, layer, cx + Math.cos(angle) * r, y, cz + Math.sin(angle) * r, null);
                }
                break;
            case SPIRAL:
                for (int i : indices(layer, time)) {
                    double u = i / (double) Math.max(1, count - 1);
                    double angle = time * speed + u * 4 * Math.PI;
                    double y = cy - h + u * 2 * h;
                    spawn(world, layer, cx + Math.cos(angle) * r, y, cz + Math.sin(angle) * r, null);
                }
                break;
            case DNA:
                for (int i : indices(layer, time)) {
                    int strand = i % 2;
                    int k = i / 2;
                    double u = k / (double) Math.max(1, count / 2 - 1);
                    double angle = time * speed + strand * Math.PI + k * 0.7;
                    double y = cy - h + u * 2 * h;
                    spawn(world, layer, cx + Math.cos(angle) * r, y, cz + Math.sin(angle) * r, null);
                }
                break;
            case VORTEX:
                for (int i : indices(layer, time)) {
                    double phase = frac(time * speed * 0.04 + i / (double) count);
                    double angle = time * speed * 0.25 + phase * 6 * Math.PI;
                    double radius = r * (0.25 + 0.75 * phase);
                    double y = cy - h + phase * 2 * h;
                    spawn(world, layer, cx + Math.cos(angle) * radius, y, cz + Math.sin(angle) * radius, null);
                }
                break;
            case GALAXY:
                for (int i : indices(layer, time)) {
                    double u = i / (double) Math.max(1, count - 1);
                    double radius = r * Math.sqrt(u);
                    double angle = time * speed + u * 4 * Math.PI;
                    double y = cy + Math.sin(angle) * 0.04;
                    spawn(world, layer, cx + Math.cos(angle) * radius, y, cz + Math.sin(angle) * radius, null);
                }
                break;
            case DRAGON:
                double head = time * speed;
                // The body is drawn on every other engine tick to halve the particle
                // budget; the head and breath keep the dragon alive in between.
                if ((time & 1) == 0) {
                    for (int i = 0; i < count; i++) {
                        double bodyAngle = head - i * 0.35;
                        double y = cy + h + Math.sin(bodyAngle * 3 + i * 0.3) * 0.4 + Math.sin(time * 0.1) * 0.12;
                        spawn(world, layer, cx + Math.cos(bodyAngle) * r, y, cz + Math.sin(bodyAngle) * r, null);
                    }
                }
                double headY = cy + h + Math.sin(head * 3) * 0.4 + Math.sin(time * 0.1) * 0.12;
                spawn(world, layer, cx + Math.cos(head) * r, headY, cz + Math.sin(head) * r, layer.getHeadParticle());
                for (int j = 0; j < 2; j++) {
                    double breathAngle = head + 0.4 + j * 0.12;
                    double breathY = headY + (pseudo(j, time) - 0.5) * 0.25;
                    spawn(world, layer, cx + Math.cos(breathAngle) * r, breathY,
                            cz + Math.sin(breathAngle) * r, layer.getHeadParticle());
                }
                break;
            case HEART:
                for (int i : indices(layer, time)) {
                    double s = i * TWO_PI / count + time * speed;
                    double hx = 16 * Math.pow(Math.sin(s), 3);
                    double hy = 13 * Math.cos(s) - 5 * Math.cos(2 * s) - 2 * Math.cos(3 * s) - Math.cos(4 * s);
                    double scale = r / 16 * 0.9;
                    double rot = time * speed * 0.4;
                    double x = cx + (hx * scale) * Math.cos(rot);
                    double z = cz + (hx * scale) * Math.sin(rot);
                    double y = cy + h + hy * scale;
                    spawn(world, layer, x, y, z, null);
                }
                break;
            case PULSE:
                double pulseRadius = r * (0.3 + 0.7 * frac(time * speed * 0.06));
                for (int i : indices(layer, time)) {
                    double angle = i * TWO_PI / count;
                    spawn(world, layer, cx + Math.cos(angle) * pulseRadius, cy + h,
                            cz + Math.sin(angle) * pulseRadius, null);
                }
                break;
            case CROWN:
                for (int i : indices(layer, time)) {
                    double angle = i * TWO_PI / count + time * speed;
                    double y = cy + h + (i % 3 == 0 ? 0.3 : 0);
                    spawn(world, layer, cx + Math.cos(angle) * r, y, cz + Math.sin(angle) * r, null);
                }
                break;
            case AURA:
                long seed = time / 10;
                for (int i : indices(layer, time)) {
                    double radius = r * (0.35 + 0.65 * pseudo(i, seed + 3));
                    double angle = pseudo(i, seed + 7) * TWO_PI;
                    double y = cy + (pseudo(i, seed + 11) * 2 - 1) * h * 0.5;
                    spawn(world, layer, cx + Math.cos(angle) * radius, y, cz + Math.sin(angle) * radius, null);
                }
                break;
            case SHIELD:
                for (int i : indices(layer, time)) {
                    double u = i / (double) Math.max(1, count - 1);
                    double lat = u * Math.PI;
                    double ringRadius = r * Math.sin(lat);
                    double y = cy + h * Math.cos(lat);
                    double angle = time * speed + i * 0.9;
                    spawn(world, layer, cx + Math.cos(angle) * ringRadius, y, cz + Math.sin(angle) * ringRadius, null);
                }
                break;
            default:
                break;
        }
    }

    /**
     * The subset of shape points drawn this tick (cycling window, see class doc).
     */
    private static int[] indices(ParticleLayer layer, long time) {
        int count = layer.getCount();
        int perTick = Math.max(1, Math.min(layer.getPerTick(), count));
        if (perTick >= count) {
            int[] all = new int[count];
            for (int i = 0; i < count; i++) {
                all[i] = i;
            }
            return all;
        }
        int[] window = new int[perTick];
        int start = (int) ((Math.abs(time) * perTick) % count);
        for (int k = 0; k < perTick; k++) {
            window[k] = (start + k) % count;
        }
        return window;
    }

    /**
     * Deterministic pseudo-random in [0,1): identical inputs give identical
     * results, so animations do not flicker randomly.
     */
    private static double pseudo(int i, long seed) {
        double v = Math.sin(i * 127.1 + seed * 311.7) * 43758.5453;
        return v - Math.floor(v);
    }

    private static double frac(double value) {
        return value - Math.floor(value);
    }

    /**
     * Spawns one particle at the given position.
     *
     * <p>IMPORTANT: only the two spawnParticle overloads below are used - the ones
     * WITHOUT the "boolean force" flag. Paper 1.21.4+ removed/changed the force
     * overloads, and its plugin remapper rewrites such calls into the generic
     * data overload (crashing with "data should be Void"). These two overloads
     * exist unchanged on every version from 1.20.1 to 1.26.x.</p>
     */
    private void spawn(World world, ParticleLayer layer, double x, double y, double z, Particle overrideParticle) {
        Particle particle = overrideParticle != null ? overrideParticle : layer.getParticle();
        if (ParticleUtil.isDust(particle) && layer.getDustOptions() != null) {
            world.spawnParticle(particle, x, y, z, 1, 0, 0, 0, layer.getExtra(), layer.getDustOptions());
        } else {
            world.spawnParticle(particle, x, y, z, 1, 0, 0, 0, layer.getExtra());
        }
    }
}
