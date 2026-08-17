package skyxnetwork.net.seasonvault.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.Map;

/**
 * MiniMessage parsing helpers.
 *
 * <p>Placeholders are replaced AFTER parsing: this keeps arbitrary placeholder
 * values (player names, item descriptions, ...) safe even if they contain
 * characters like "&lt;" that would otherwise break MiniMessage parsing.</p>
 */
public final class TextUtil {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private TextUtil() {
    }

    public static Component parse(String text) {
        return MINI_MESSAGE.deserialize(text == null ? "" : text);
    }

    public static Component parse(String text, Map<String, String> placeholders) {
        Component component = parse(text);
        if (placeholders == null || placeholders.isEmpty()) {
            return component;
        }
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            if (entry.getValue() == null) continue;
            // Keys are given without braces; match the full {key} token only.
            // (Matching the bare word would also corrupt text inside other tokens.)
            String token = entry.getKey().startsWith("{")
                    ? entry.getKey()
                    : "{" + entry.getKey() + "}";
            component = component.replaceText(builder ->
                    builder.matchLiteral(token).replacement(entry.getValue()));
        }
        return component;
    }

    /**
     * Flattens a component to legacy section colors (used for console output).
     */
    public static String toLegacy(Component component) {
        return LEGACY.serialize(component);
    }
}
