package skyxnetwork.net.seasonvault.util;

import org.bukkit.command.CommandSender;
import skyxnetwork.net.seasonvault.SeasonVault;
import skyxnetwork.net.seasonvault.manager.EconomyManager;
import skyxnetwork.net.seasonvault.storage.StorageManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Professional startup/shutdown console banner with colored ASCII art and a
 * live status report of the storage and every soft-dependency.
 *
 * <p>Messages are sent as Adventure components to the console sender, so Paper
 * renders them with full MiniMessage formatting (gradients and 24-bit colors
 * become ANSI escapes on consoles/panels that support them).</p>
 */
public final class ConsoleBanner {

    private ConsoleBanner() {
    }

    /**
     * ANSI-Shadow style block glyphs, 6 rows each. Every row of a glyph has the
     * same width so columns stay perfectly aligned when glyphs are concatenated.
     * Order: S E A S O N  V A U L T
     */
    private static final String[][] GLYPHS = {
            // S
            {"███████╗", "██╔════╝", "███████╗", "╚════██║", "███████║", "╚══════╝"},
            // E
            {"███████╗", "██╔════╝", "█████╗  ", "██╔══╝  ", "███████╗", "╚══════╝"},
            // A
            {" █████╗ ", "██╔══██╗", "███████║", "██╔══██║", "██║  ██║", "╚═╝  ╚═╝"},
            // S
            {"███████╗", "██╔════╝", "███████╗", "╚════██║", "███████║", "╚══════╝"},
            // O
            {" ██████╗", "██╔═══██╗", "██║   ██║", "██║   ██║", "╚██████╔╝", " ╚═════╝"},
            // N
            {"███╗   ██╗", "████╗  ██║", "██╔██╗ ██║", "██║╚██╗██║", "██║ ╚████║", "╚═╝  ╚═══╝"},
            // V
            {"██╗   ██╗", "██║   ██║", "██║   ██║", "╚██╗ ██╔╝", " ╚████╔╝ ", "  ╚═══╝  "},
            // A
            {" █████╗ ", "██╔══██╗", "███████║", "██╔══██║", "██║  ██║", "╚═╝  ╚═╝"},
            // U
            {"██╗   ██╗", "██║   ██║", "██║   ██║", "██║   ██║", "╚██████╔╝", " ╚═════╝ "},
            // L
            {"██╗     ", "██║     ", "██║     ", "██║     ", "███████╗", "╚══════╝"},
            // T
            {"████████╗", "╚══██╔══╝", "   ██║   ", "   ██║   ", "   ██║   ", "   ╚═╝   "},
    };

    private static final String BORDER =
            "<dark_gray>========================================================</dark_gray>";

    private static final String GOLD = "<gradient:#FFD700:#FF8C00>";

    // getDescription is deprecated by modern Paper API snapshots in favor of
    // getPluginMeta, which does not exist on 1.20.1 server builds (the oldest
    // runtime we support), so the old method is kept on purpose.
    @SuppressWarnings("deprecation")
    public static void printStartup(SeasonVault plugin) {
        CommandSender console = plugin.getServer().getConsoleSender();
        String version = plugin.getDescription().getVersion();

        console.sendMessage(TextUtil.parse(""));
        for (String line : render(0, 6)) {
            console.sendMessage(TextUtil.parse(GOLD + line + "</gradient>"));
        }
        for (String line : render(6, 11)) {
            console.sendMessage(TextUtil.parse(GOLD + line + "</gradient>"));
        }
        console.sendMessage(TextUtil.parse(""));
        console.sendMessage(TextUtil.parse(BORDER));
        console.sendMessage(TextUtil.parse("<gray>Version:</gray> <white>" + version
                + "</white>   <gray>Author:</gray> <white>XPaladiumyX</white>"));
        console.sendMessage(TextUtil.parse("<gray>Storage:</gray> " + storageStatus(plugin)));
        console.sendMessage(TextUtil.parse(""));
        console.sendMessage(TextUtil.parse("<gray><bold>Integrations</bold></gray>"));
        console.sendMessage(TextUtil.parse("<gray>- Economy (Vault):</gray> " + economyStatus(plugin)));
        console.sendMessage(TextUtil.parse("<gray>- ItemsAdder:</gray> " + hookStatus(plugin, "itemsadder")));
        console.sendMessage(TextUtil.parse("<gray>- Oraxen:</gray> " + hookStatus(plugin, "oraxen")));
        console.sendMessage(TextUtil.parse("<gray>- PlaceholderAPI:</gray> "
                + (plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI") != null
                ? "<green>Found (expansion registered)</green>" : "<gray>Not found</gray>")));
        console.sendMessage(TextUtil.parse("<gray>- DecentHolograms:</gray> "
                + (plugin.getServer().getPluginManager().getPlugin("DecentHolograms") != null
                ? "<green>Found</green>" : "<gray>Not found (built-in holograms used)</gray>")));
        console.sendMessage(TextUtil.parse(BORDER));
        console.sendMessage(TextUtil.parse(""));
    }

    public static void printShutdown(SeasonVault plugin) {
        CommandSender console = plugin.getServer().getConsoleSender();
        console.sendMessage(TextUtil.parse(""));
        console.sendMessage(TextUtil.parse(GOLD + "SeasonVault</gradient> <gray>disabled"
                + " - all open vaults have been saved.</gray>"));
        console.sendMessage(TextUtil.parse(""));
    }

    private static String storageStatus(SeasonVault plugin) {
        StorageManager storage = plugin.getStorageManager();
        if (!storage.isAvailable()) {
            return "<red>DISABLED - check the storage section of config.yml</red>";
        }
        String type = plugin.getConfigManager().getStorageType().toUpperCase(Locale.ROOT);
        return "<green>" + type + " (connected)</green>";
    }

    private static String economyStatus(SeasonVault plugin) {
        EconomyManager economy = plugin.getEconomyManager();
        if (economy == null) {
            return "<gray>Vault not found</gray>";
        }
        if (economy.isReady()) {
            return "<green>Enabled via Vault</green>";
        }
        if (plugin.getConfigManager().isEconomyEnabled()) {
            return "<yellow>Vault found, but no economy provider</yellow>";
        }
        return "<gray>Disabled in config.yml</gray>";
    }

    private static String hookStatus(SeasonVault plugin, String prefix) {
        return plugin.getCustomItemManager().hasProvider(prefix)
                ? "<green>Found (hooked)</green>"
                : "<gray>Not found</gray>";
    }

    private static List<String> render(int from, int to) {
        List<String> lines = new ArrayList<>();
        for (int row = 0; row < 6; row++) {
            StringBuilder sb = new StringBuilder();
            for (int glyph = from; glyph < to; glyph++) {
                sb.append(GLYPHS[glyph][row]).append(' ');
            }
            lines.add(sb.toString());
        }
        return lines;
    }
}
