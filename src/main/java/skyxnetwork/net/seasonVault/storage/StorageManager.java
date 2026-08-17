package skyxnetwork.net.seasonvault.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import skyxnetwork.net.seasonvault.SeasonVault;
import skyxnetwork.net.seasonvault.data.VaultData;
import skyxnetwork.net.seasonvault.util.ItemSerializer;

import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * Async database layer backed by HikariCP (SQLite or MySQL).
 *
 * <p>ALL database calls run on a dedicated single-thread executor - the main thread
 * is never blocked. A single worker thread also guarantees that save operations for
 * a given player execute in submission order, so a vault can never be overwritten
 * with older data. Results are delivered back to the main thread through
 * {@link #mainThreadExecutor()}.</p>
 */
public final class StorageManager {

    private final SeasonVault plugin;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "SeasonVault-DB");
        thread.setDaemon(true);
        return thread;
    });

    private HikariDataSource dataSource;
    private boolean mysql;
    private boolean available;

    public StorageManager(SeasonVault plugin) {
        this.plugin = plugin;
    }

    public void init() {
        var cfg = plugin.getConfigManager();
        HikariConfig hikari = new HikariConfig();
        hikari.setPoolName("SeasonVault-Pool");
        hikari.setConnectionTimeout(10_000L);
        hikari.setIdleTimeout(600_000L);
        hikari.setMaxLifetime(1_800_000L);
        if (cfg.getStorageType().equals("mysql")) {
            mysql = true;
            hikari.setJdbcUrl("jdbc:mysql://" + cfg.getMysqlHost() + ":" + cfg.getMysqlPort()
                    + "/" + cfg.getMysqlDatabase());
            hikari.setUsername(cfg.getMysqlUsername());
            hikari.setPassword(cfg.getMysqlPassword());
            hikari.setMaximumPoolSize(cfg.getMysqlPoolSize());
            hikari.addDataSourceProperty("useSSL", String.valueOf(cfg.getMysqlSsl()));
            for (String property : cfg.getMysqlExtraProperties()) {
                String[] parts = property.split("=", 2);
                if (parts.length == 2) {
                    hikari.addDataSourceProperty(parts[0].trim(), parts[1].trim());
                }
            }
        } else {
            mysql = false;
            File dbFile = new File(plugin.getDataFolder(), cfg.getSqliteFile());
            hikari.setJdbcUrl("jdbc:sqlite:" + dbFile.getAbsolutePath());
            // SQLite does not support concurrent writers; a single connection is safest.
            hikari.setMaximumPoolSize(1);
        }
        try {
            dataSource = new HikariDataSource(hikari);
            available = true;
            // Submitted first on the single worker thread, so the table exists before
            // any user-triggered load/save runs.
            CompletableFuture.runAsync(this::createTable, executor)
                    .exceptionally(ex -> {
                        available = false;
                        plugin.getLogger().log(Level.SEVERE, "Failed to create the SeasonVault table.", ex);
                        return null;
                    });
        } catch (Exception e) {
            available = false;
            plugin.getLogger().log(Level.SEVERE,
                    "Could not connect to the database. Vault storage is DISABLED. "
                            + "Check the storage section of config.yml.", e);
        }
    }

    private void createTable() {
        String column = mysql ? "LONGTEXT" : "TEXT";
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS seasonvault_vaults ("
                    + "player_uuid VARCHAR(36) NOT NULL PRIMARY KEY, "
                    + "vault_data " + column + " NOT NULL, "
                    + "bonus_slots INT NOT NULL DEFAULT 0, "
                    + "updated_at BIGINT NOT NULL DEFAULT 0"
                    + ")");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS seasonvault_overflow ("
                    + "player_uuid VARCHAR(36) NOT NULL PRIMARY KEY, "
                    + "overflow_data " + column + " NOT NULL, "
                    + "updated_at BIGINT NOT NULL DEFAULT 0"
                    + ")");
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create SeasonVault tables.", e);
        }
    }

    public boolean isAvailable() {
        return available;
    }

    /**
     * Executor that hops a callback back onto the main thread (GUI and Bukkit API
     * calls must never run off-thread).
     */
    public Executor mainThreadExecutor() {
        return runnable -> plugin.getServer().getScheduler().runTask(plugin, runnable);
    }

    public CompletableFuture<VaultData> load(UUID uuid) {
        return CompletableFuture.supplyAsync(() -> loadSync(uuid), executor);
    }

    private VaultData loadSync(UUID uuid) {
        VaultData data = new VaultData();
        if (!available) return data;
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT vault_data, bonus_slots FROM seasonvault_vaults WHERE player_uuid = ?")) {
            statement.setString(1, uuid.toString());
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    data.getItems().putAll(ItemSerializer.deserializeVault(result.getString("vault_data")));
                    data.setBonusSlots(result.getInt("bonus_slots"));
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to load vault data for " + uuid, e);
        }
        return data;
    }

    public CompletableFuture<Void> save(UUID uuid, VaultData data) {
        return CompletableFuture.runAsync(() -> {
            if (!saveSync(uuid, data)) {
                // Fail the future so the GUI manager keeps the snapshot in memory
                // and retries it automatically (see VaultGuiManager#saveSnapshot).
                throw new IllegalStateException("Vault save failed for " + uuid);
            }
        }, executor);
    }

    /**
     * Blocking save. ONLY used during plugin shutdown, where an async write could
     * be cancelled before it finishes.
     */
    public void saveBlocking(UUID uuid, VaultData data) {
        if (!saveSync(uuid, data)) {
            plugin.getLogger().log(Level.SEVERE,
                    "Could not save the vault of " + uuid + " during shutdown.");
        }
    }

    private boolean saveSync(UUID uuid, VaultData data) {
        if (!available) return false;
        // Serialization is intentionally done on the worker thread. A broken
        // custom item must never crash the server - it just fails the save,
        // which triggers the retry pipeline and a clear error log.
        String serialized;
        try {
            serialized = ItemSerializer.serializeVault(data.getItems());
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to serialize the vault of " + uuid, e);
            return false;
        }
        try (Connection connection = dataSource.getConnection()) {
            upsert(connection, uuid.toString(), serialized, data.getBonusSlots());
            return true;
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save vault data for " + uuid, e);
            return false;
        }
    }

    public CompletableFuture<Void> clear(UUID uuid) {
        return CompletableFuture.runAsync(() -> {
            if (!available) return;
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement(
                         "DELETE FROM seasonvault_vaults WHERE player_uuid = ?")) {
                statement.setString(1, uuid.toString());
                statement.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.SEVERE, "Failed to clear vault data for " + uuid, e);
            }
        }, executor);
    }

    private void upsert(Connection connection, String uuid, String data, int bonusSlots) throws SQLException {
        long now = System.currentTimeMillis();
        if (mysql) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO seasonvault_vaults (player_uuid, vault_data, bonus_slots, updated_at) "
                            + "VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE "
                            + "vault_data = ?, bonus_slots = ?, updated_at = ?")) {
                statement.setString(1, uuid);
                statement.setString(2, data);
                statement.setInt(3, bonusSlots);
                statement.setLong(4, now);
                statement.setString(5, data);
                statement.setInt(6, bonusSlots);
                statement.setLong(7, now);
                statement.executeUpdate();
            }
        } else {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT OR REPLACE INTO seasonvault_vaults "
                            + "(player_uuid, vault_data, bonus_slots, updated_at) VALUES (?, ?, ?, ?)")) {
                statement.setString(1, uuid);
                statement.setString(2, data);
                statement.setInt(3, bonusSlots);
                statement.setLong(4, now);
                statement.executeUpdate();
            }
        }
    }

    // --------------------------------------------------------------- overflow

    public CompletableFuture<Map<Integer, ItemStack>> loadOverflow(UUID uuid) {
        return CompletableFuture.supplyAsync(() -> loadOverflowSync(uuid), executor);
    }

    private Map<Integer, ItemStack> loadOverflowSync(UUID uuid) {
        Map<Integer, ItemStack> items = new HashMap<>();
        if (!available) return items;
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT overflow_data FROM seasonvault_overflow WHERE player_uuid = ?")) {
            statement.setString(1, uuid.toString());
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    items.putAll(ItemSerializer.deserializeVault(result.getString("overflow_data")));
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to load overflow data for " + uuid, e);
        }
        return items;
    }

    public CompletableFuture<Void> saveOverflow(UUID uuid, Map<Integer, ItemStack> items) {
        return CompletableFuture.runAsync(() -> {
            String serialized = ItemSerializer.serializeVault(items);
            long now = System.currentTimeMillis();
            try (Connection connection = dataSource.getConnection()) {
                if (mysql) {
                    try (PreparedStatement statement = connection.prepareStatement(
                            "INSERT INTO seasonvault_overflow (player_uuid, overflow_data, updated_at) "
                                    + "VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE overflow_data = ?, updated_at = ?")) {
                        statement.setString(1, uuid.toString());
                        statement.setString(2, serialized);
                        statement.setLong(3, now);
                        statement.setString(4, serialized);
                        statement.setLong(5, now);
                        statement.executeUpdate();
                    }
                } else {
                    try (PreparedStatement statement = connection.prepareStatement(
                            "INSERT OR REPLACE INTO seasonvault_overflow "
                                    + "(player_uuid, overflow_data, updated_at) VALUES (?, ?, ?)")) {
                        statement.setString(1, uuid.toString());
                        statement.setString(2, serialized);
                        statement.setLong(3, now);
                        statement.executeUpdate();
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.SEVERE, "Failed to save overflow data for " + uuid, e);
            }
        }, executor);
    }

    public CompletableFuture<Void> clearOverflow(UUID uuid) {
        return CompletableFuture.runAsync(() -> {
            if (!available) return;
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement(
                         "DELETE FROM seasonvault_overflow WHERE player_uuid = ?")) {
                statement.setString(1, uuid.toString());
                statement.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.SEVERE, "Failed to clear overflow data for " + uuid, e);
            }
        }, executor);
    }

    public CompletableFuture<Boolean> hasOverflow(UUID uuid) {
        return CompletableFuture.supplyAsync(() -> {
            if (!available) return false;
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement(
                         "SELECT 1 FROM seasonvault_overflow WHERE player_uuid = ?")) {
                statement.setString(1, uuid.toString());
                try (ResultSet result = statement.executeQuery()) {
                    return result.next();
                }
            } catch (SQLException e) {
                return false;
            }
        }, executor);
    }

    public void shutdown() {
        executor.shutdown();
        try {
            executor.awaitTermination(10, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        if (dataSource != null) {
            dataSource.close();
        }
    }
}
