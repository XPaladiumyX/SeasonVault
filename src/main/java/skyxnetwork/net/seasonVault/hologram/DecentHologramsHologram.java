package skyxnetwork.net.seasonvault.hologram;

import org.bukkit.Location;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * DecentHolograms hook via reflection - zero compile-time dependency.
 *
 * <p>The DecentHolograms API has changed across versions, so we probe a couple of
 * known DHAPI.createHologram signatures and fail safely (the caller then falls back
 * to the built-in hologram engine).</p>
 */
public final class DecentHologramsHologram implements Hologram {

    private final String id;
    private final Class<?> dhapiClass;

    public DecentHologramsHologram(Location location, List<String> lines) throws Exception {
        dhapiClass = Class.forName("eu.decentsoftware.holograms.api.DHAPI");
        id = "seasonvault_" + UUID.randomUUID();
        Location anchor = location.clone().add(0.5, 1.05, 0.5);
        Object hologram = null;
        try {
            Method create = dhapiClass.getMethod("createHologram", String.class, Location.class, List.class);
            hologram = create.invoke(null, id, anchor, new ArrayList<>(lines));
        } catch (NoSuchMethodException e) {
            Method create = dhapiClass.getMethod("createHologram",
                    String.class, Location.class, boolean.class, List.class);
            hologram = create.invoke(null, id, anchor, false, new ArrayList<>(lines));
        }
        if (hologram == null) {
            throw new IllegalStateException("DecentHolograms returned no hologram instance.");
        }
    }

    @Override
    public void delete() {
        try {
            Method remove = dhapiClass.getMethod("removeHologram", String.class);
            remove.invoke(null, id);
        } catch (Throwable t1) {
            // Older/newer API: resolve the hologram and call delete() on it.
            try {
                Method get = dhapiClass.getMethod("getHologram", String.class);
                Object hologram = get.invoke(null, id);
                if (hologram != null) {
                    hologram.getClass().getMethod("delete").invoke(hologram);
                }
            } catch (Throwable ignored) {
                // Hologram removal failed; it will disappear after a server restart anyway.
            }
        }
    }
}
