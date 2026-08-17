package skyxnetwork.net.seasonvault.manager;

import org.bukkit.inventory.ItemStack;
import skyxnetwork.net.seasonvault.SeasonVault;
import skyxnetwork.net.seasonvault.util.ItemUtil;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;

/**
 * Writes every deposit/withdrawal to a dedicated, rotating log file:
 * /plugins/SeasonVault/logs/2026-08-17.log
 *
 * <p>One file per day (pattern from config.yml) plus optional retention cleanup.
 * Writes happen on a dedicated thread so disk I/O never touches the main thread.
 * Nothing is printed to the console to avoid spam.</p>
 */
public final class LogManager {

    public enum LogAction {
        DEPOSIT,
        WITHDRAW
    }

    private final SeasonVault plugin;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "SeasonVault-Logger");
        thread.setDaemon(true);
        return thread;
    });

    public LogManager(SeasonVault plugin) {
        this.plugin = plugin;
    }

    public void init() {
        cleanup();
    }

    public void reload() {
        cleanup();
    }

    /**
     * Logs a deposit/withdrawal. The description is built on the calling thread;
     * only the file write is asynchronous.
     */
    public void log(LogAction action, UUID playerUuid, String playerName, ItemStack item, int slot) {
        if (!plugin.getConfigManager().isLoggingEnabled()) return;
        String customId = plugin.getCustomItemManager().getItemId(item);
        String description = ItemUtil.describe(item, customId);
        executor.submit(() -> appendLine(action, playerUuid, playerName, slot, description));
    }

    private void appendLine(LogAction action, UUID playerUuid, String playerName, int slot, String description) {
        try {
            File directory = new File(plugin.getDataFolder(), "logs");
            directory.mkdirs();
            String date = new SimpleDateFormat(plugin.getConfigManager().getLogDatePattern()).format(new Date());
            File file = new File(directory, date + ".log");
            String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
            String line = "[" + timestamp + "] player=" + playerUuid + " name=" + playerName
                    + " action=" + action.name() + " slot=" + slot + " item=" + description;
            try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(
                    new FileOutputStream(file, true), StandardCharsets.UTF_8))) {
                writer.write(line);
                writer.newLine();
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Failed to write to the vault log file.", e);
        }
    }

    /**
     * Deletes log files older than the configured retention period (0 = keep forever).
     */
    private void cleanup() {
        int retentionDays = plugin.getConfigManager().getLogRetentionDays();
        if (retentionDays <= 0) return;
        executor.submit(() -> {
            File directory = new File(plugin.getDataFolder(), "logs");
            File[] files = directory.listFiles((dir, name) -> name.endsWith(".log"));
            if (files == null) return;
            long cutoff = System.currentTimeMillis() - retentionDays * 24L * 3_600_000L;
            for (File file : files) {
                if (file.lastModified() < cutoff && !file.delete()) {
                    plugin.getLogger().log(Level.WARNING, "Could not delete old log file " + file.getName());
                }
            }
        });
    }

    public void shutdown() {
        executor.shutdown();
    }
}
