package skyxnetwork.net.seasonvault.particle;

import org.bukkit.Particle;

/**
 * One layer of a particle preset: a shape with its particle type, geometry and
 * animation parameters. Parsed from the preset YAML files in the particles/ folder.
 */
public final class ParticleLayer {

    private final ParticleShape shape;
    private final Particle particle;
    private final Particle headParticle;
    private final int count;
    private final int perTick;
    private final double radius;
    private final double height;
    private final double speed;
    private final double extra;
    private final Particle.DustOptions dustOptions;

    public ParticleLayer(ParticleShape shape, Particle particle, Particle headParticle, int count,
                         int perTick, double radius, double height, double speed, double extra,
                         Particle.DustOptions dustOptions) {
        this.shape = shape;
        this.particle = particle;
        this.headParticle = headParticle;
        this.count = count;
        this.perTick = perTick;
        this.radius = radius;
        this.height = height;
        this.speed = speed;
        this.extra = extra;
        this.dustOptions = dustOptions;
    }

    public ParticleShape getShape() {
        return shape;
    }

    public Particle getParticle() {
        return particle;
    }

    /** Only used by the DRAGON shape (head + breath); null = same as the body particle. */
    public Particle getHeadParticle() {
        return headParticle;
    }

    public int getCount() {
        return count;
    }

    /**
     * How many points of the shape are drawn per engine tick (the rest are
     * cycled through on following ticks). Keeps the per-second particle
     * budget low while the animation stays smooth.
     */
    public int getPerTick() {
        return perTick;
    }

    public double getRadius() {
        return radius;
    }

    public double getHeight() {
        return height;
    }

    public double getSpeed() {
        return speed;
    }

    public double getExtra() {
        return extra;
    }

    public Particle.DustOptions getDustOptions() {
        return dustOptions;
    }
}
