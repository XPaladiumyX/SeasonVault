package skyxnetwork.net.seasonvault.config;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import skyxnetwork.net.seasonvault.SeasonVault;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Central access to config.yml. All default values live here so a missing
 * or outdated config file never breaks the plugin.
 */
public final class ConfigManager {

    private final SeasonVault plugin;
    private FileConfiguration config;

    public ConfigManager(SeasonVault plugin) {
        this.plugin = plugin;
    }

    public void load() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        this.config = plugin.getConfig();
    }

    // ---------------------------------------------------------------- storage

    public String getStorageType() {
        String type = config.getString("storage.type", "sqlite");
        if (type == null) return "sqlite";
        return type.toLowerCase(Locale.ROOT).equals("mysql") ? "mysql" : "sqlite";
    }

    public String getSqliteFile() {
        return config.getString("storage.sqlite.file", "vault.db");
    }

    public String getMysqlHost() {
        return config.getString("storage.mysql.host", "localhost");
    }

    public int getMysqlPort() {
        return config.getInt("storage.mysql.port", 3306);
    }

    public String getMysqlDatabase() {
        return config.getString("storage.mysql.database", "seasonvault");
    }

    public String getMysqlUsername() {
        return config.getString("storage.mysql.username", "root");
    }

    public String getMysqlPassword() {
        return config.getString("storage.mysql.password", "");
    }

    public int getMysqlPoolSize() {
        return Math.max(1, config.getInt("storage.mysql.pool-size", 5));
    }

    public boolean getMysqlSsl() {
        return config.getBoolean("storage.mysql.ssl", false);
    }

    public List<String> getMysqlExtraProperties() {
        return config.getStringList("storage.mysql.extra-properties");
    }

    public long getSaveIntervalTicks() {
        return Math.max(20L, config.getLong("storage.save-interval-ticks", 1200L));
    }

    // ------------------------------------------------------------------ slots

    public int getDefaultSlots() {
        return Math.max(0, config.getInt("slots.default-slots", 9));
    }

    public int getMaxSlots() {
        return Math.max(1, config.getInt("slots.max-slots", 500));
    }

    /**
     * Dynamic map of bonus slot permissions (node -&gt; bonus amount).
     * Preserves file order so the slot breakdown reads naturally.
     *
     * <p>Supports two config formats:
     * <ul>
     *   <li>New format (list): {@code [{permission: "node", slots: 9}, ...]}</li>
     *   <li>Legacy format (map): {@code {"node": 9, ...}} — kept for backward compat</li>
     * </ul>
     */
    public Map<String, Integer> getBonusPermissions() {
        Map<String, Integer> map = new LinkedHashMap<>();

        // New format: list of maps (avoids Bukkit's dotted-key path issue)
        List<?> list = config.getList("slots.bonus-permissions");
        if (list != null) {
            for (Object entry : list) {
                if (!(entry instanceof Map)) continue;
                Map<?, ?> m = (Map<?, ?>) entry;
                String perm = String.valueOf(m.get("permission"));
                Object slotsObj = m.get("slots");
                int slots = slotsObj instanceof Number ? ((Number) slotsObj).intValue() : 0;
                if (!perm.isEmpty() && slots > 0) {
                    map.put(perm, slots);
                }
            }
            if (!map.isEmpty()) return map;
        }

        // Legacy format fallback: map with dotted keys
        // Bukkit YAML splits dotted keys into nested paths, so
        // "seasonvault.slots.9": 9 becomes seasonvault -> slots -> 9 = 9.
        // We must use getKeys(true) to walk the full tree and find integer leaves.
        ConfigurationSection section = config.getConfigurationSection("slots.bonus-permissions");
        if (section == null) return map;
        for (String path : section.getKeys(true)) {
            Object val = section.get(path);
            if (val instanceof Number) {
                int bonus = ((Number) val).intValue();
                if (bonus > 0) map.put(path, bonus);
            }
        }
        return map;
    }

    // -------------------------------------------------------------- blacklist

    public List<String> getBlacklist() {
        return config.getStringList("blacklist.items");
    }

    public void addBlacklist(String entry) {
        List<String> list = new ArrayList<>(getBlacklist());
        if (!list.contains(entry)) list.add(entry);
        config.set("blacklist.items", list);
        plugin.saveConfig();
    }

    public void removeBlacklist(String entry) {
        List<String> list = new ArrayList<>(getBlacklist());
        list.remove(entry);
        config.set("blacklist.items", list);
        plugin.saveConfig();
    }

    // -------------------------------------------------------------------- gui

    public String getGuiTitle() {
        return config.getString("gui.title", "<gold>Season Vault</gold>");
    }

    public int getGuiRows() {
        return Math.max(1, Math.min(6, config.getInt("gui.rows", 6)));
    }

    public Material getGuiFillerMaterial() {
        return material("gui.filler.material", Material.GRAY_STAINED_GLASS_PANE);
    }

    public String getGuiFillerCustomId() {
        return config.getString("gui.filler.custom-id", "");
    }

    public int getGuiFillerModelData() {
        return Math.max(0, config.getInt("gui.filler.model-data", 0));
    }

    public String getGuiFillerName() {
        return config.getString("gui.filler.name", "<dark_gray>");
    }

    public Material getGuiUnavailableMaterial() {
        return material("gui.unavailable-slot.material", Material.BLACK_STAINED_GLASS_PANE);
    }

    public String getGuiUnavailableCustomId() {
        return config.getString("gui.unavailable-slot.custom-id", "");
    }

    public int getGuiUnavailableModelData() {
        return Math.max(0, config.getInt("gui.unavailable-slot.model-data", 0));
    }

    public String getGuiUnavailableName() {
        return config.getString("gui.unavailable-slot.name", "<dark_gray>");
    }

    public Material getGuiLockedMaterial() {
        return material("gui.locked-slot.material", Material.BARRIER);
    }

    public String getGuiLockedName() {
        return config.getString("gui.locked-slot.name", "<red>Locked</red>");
    }

    public List<String> getGuiLockedLore() {
        return config.getStringList("gui.locked-slot.lore");
    }

    public Material getGuiPrevPageMaterial() {
        return material("gui.previous-page.material", Material.ARROW);
    }

    public String getGuiPrevPageName() {
        return config.getString("gui.previous-page.name", "<yellow>Previous page</yellow>");
    }

    public Material getGuiNextPageMaterial() {
        return material("gui.next-page.material", Material.ARROW);
    }

    public String getGuiNextPageName() {
        return config.getString("gui.next-page.name", "<yellow>Next page</yellow>");
    }

    // ------------------------------------------------------------- vault block

    public List<String> getVaultBlockAllowedTypes() {
        return config.getStringList("vault-block.allowed-types");
    }

    public boolean isVaultBlockParticlesEnabled() {
        return config.getBoolean("vault-block.particle.enabled", true);
    }

    /**
     * Preset applied to vault blocks without a per-block override:
     * "simple" or the name of a file in the particles/ folder.
     */
    public String getVaultBlockDefaultPreset() {
        String preset = config.getString("vault-block.particle.default-preset", "orbit");
        return preset == null || preset.isEmpty() ? "orbit" : preset;
    }

    public String getVaultBlockParticleType() {
        return config.getString("vault-block.particle.type", "FLAME");
    }

    public long getVaultBlockParticleInterval() {
        return Math.max(1L, config.getLong("vault-block.particle.interval-ticks", 10L));
    }

    public int getVaultBlockParticleCount() {
        return Math.max(0, config.getInt("vault-block.particle.count", 1));
    }

    public double getVaultBlockParticleOffsetX() {
        return config.getDouble("vault-block.particle.offset-x", 0.3);
    }

    public double getVaultBlockParticleOffsetY() {
        return config.getDouble("vault-block.particle.offset-y", 0.3);
    }

    public double getVaultBlockParticleOffsetZ() {
        return config.getDouble("vault-block.particle.offset-z", 0.3);
    }

    public double getVaultBlockParticleExtra() {
        return config.getDouble("vault-block.particle.extra", 0.0);
    }

    public boolean isVaultBlockHologramEnabled() {
        return config.getBoolean("vault-block.hologram.enabled", true);
    }

    public String getVaultBlockHologramEngine() {
        String engine = config.getString("vault-block.hologram.engine", "BUILTIN");
        return engine == null ? "BUILTIN" : engine;
    }

    public double getVaultBlockHologramLineHeight() {
        return config.getDouble("vault-block.hologram.line-height", 0.28);
    }

    public List<String> getVaultBlockHologramLines() {
        return config.getStringList("vault-block.hologram.lines");
    }

    // -------------------------------------------------------------- cooldowns

    public boolean isExtraCooldownEnabled() {
        return config.getBoolean("cooldowns.extra-cooldown.enabled", false);
    }

    public long getExtraCooldownSeconds() {
        return Math.max(0L, config.getLong("cooldowns.extra-cooldown.seconds", 30L));
    }

    // ---------------------------------------------------------------- economy

    public boolean isEconomyEnabled() {
        return config.getBoolean("economy.enabled", false);
    }

    public double getEconomyOpenCost() {
        return Math.max(0.0, config.getDouble("economy.open-cost", 0.0));
    }

    public double getEconomyDepositCost() {
        return Math.max(0.0, config.getDouble("economy.deposit-cost", 0.0));
    }

    // ---------------------------------------------------------------- logging

    public boolean isLoggingEnabled() {
        return config.getBoolean("logging.enabled", true);
    }

    public String getLogDatePattern() {
        return config.getString("logging.date-pattern", "yyyy-MM-dd");
    }

    public int getLogRetentionDays() {
        return Math.max(0, config.getInt("logging.retention-days", 30));
    }

    // ------------------------------------------------------------------ utils

    private Material material(String path, Material fallback) {
        String name = config.getString(path);
        if (name == null) return fallback;
        try {
            return Material.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
