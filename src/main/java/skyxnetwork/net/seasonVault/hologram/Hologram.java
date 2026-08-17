package skyxnetwork.net.seasonvault.hologram;

/**
 * A hologram attached to a vault block. Implementations:
 * {@link BuiltinHologram} (armor stands, zero dependencies) and
 * {@link DecentHologramsHologram} (reflection hook).
 */
public interface Hologram {

    /** Removes the hologram from the world. */
    void delete();
}
