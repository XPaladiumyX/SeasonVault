package skyxnetwork.net.seasonvault;

import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import skyxnetwork.net.seasonvault.command.VaultCommand;
import skyxnetwork.net.seasonvault.config.ConfigManager;
import skyxnetwork.net.seasonvault.config.Messages;
import skyxnetwork.net.seasonvault.integration.CustomItemManager;
import skyxnetwork.net.seasonvault.integration.PlaceholderHook;
import skyxnetwork.net.seasonvault.listener.BlockListener;
import skyxnetwork.net.seasonvault.listener.GuiListener;
import skyxnetwork.net.seasonvault.listener.PlayerListener;
import skyxnetwork.net.seasonvault.manager.BlacklistManager;
import skyxnetwork.net.seasonvault.manager.BlockManager;
import skyxnetwork.net.seasonvault.manager.CooldownManager;
import skyxnetwork.net.seasonvault.manager.EconomyManager;
import skyxnetwork.net.seasonvault.manager.LogManager;
import skyxnetwork.net.seasonvault.manager.VaultGuiManager;
import skyxnetwork.net.seasonvault.manager.VaultManager;
import skyxnetwork.net.seasonvault.storage.StorageManager;
import skyxnetwork.net.seasonvault.util.ConsoleBanner;

import java.util.Map;

public final class SeasonVault extends JavaPlugin {

    private ConfigManager configManager;
    private Messages messages;
    private LogManager logManager;
    private StorageManager storageManager;
    private CustomItemManager customItemManager;
    private BlacklistManager blacklistManager;
    private EconomyManager economyManager;
    private CooldownManager cooldownManager;
    private VaultManager vaultManager;
    private VaultGuiManager guiManager;
    private BlockManager blockManager;
    private PlaceholderHook placeholderHook;

    @Override
    public void onEnable() {
        configManager = new ConfigManager(this);
        configManager.load();

        messages = new Messages(this);
        messages.load();

        logManager = new LogManager(this);
        logManager.init();

        storageManager = new StorageManager(this);
        storageManager.init();

        customItemManager = new CustomItemManager(this);
        customItemManager.init();

        blacklistManager = new BlacklistManager(this);
        cooldownManager = new CooldownManager(this);

        // Guarded instantiation: EconomyManager references Vault API classes, so it is
        // only created (and its class only loaded) when the Vault plugin is present.
        if (getServer().getPluginManager().getPlugin("Vault") != null) {
            economyManager = new EconomyManager(this);
            economyManager.init();
        }

        vaultManager = new VaultManager(this);
        guiManager = new VaultGuiManager(this);
        blockManager = new BlockManager(this);
        blockManager.init();

        VaultCommand command = new VaultCommand(this);
        getCommand("vault").setExecutor(command);
        getCommand("vault").setTabCompleter(command);

        getServer().getPluginManager().registerEvents(new GuiListener(this), this);
        getServer().getPluginManager().registerEvents(new BlockListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerListener(this), this);

        registerDynamicSlotPermissions();

        // Guarded: same lazy-loading strategy as EconomyManager.
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            placeholderHook = new PlaceholderHook(this);
            placeholderHook.registerHook();
        }

        long saveInterval = configManager.getSaveIntervalTicks();
        getServer().getScheduler().runTaskTimer(this, guiManager::saveOpenSessions, saveInterval, saveInterval);

        ConsoleBanner.printStartup(this);
        getLogger().info("SeasonVault v" + getDescription().getVersion() + " enabled successfully.");
    }

    @Override
    public void onDisable() {
        getServer().getScheduler().cancelTasks(this);
        if (guiManager != null) guiManager.saveOpenSessionsBlocking();
        if (blockManager != null) blockManager.shutdown();
        if (placeholderHook != null) placeholderHook.unregisterHook();
        if (storageManager != null) storageManager.shutdown();
        if (logManager != null) logManager.shutdown();
        ConsoleBanner.printShutdown(this);
    }

    /**
     * Reloads every configuration file and re-registers dynamic permissions.
     */
    public void reloadAll() {
        configManager.load();
        messages.load();
        blacklistManager.reload();
        blockManager.reload();
        logManager.reload();
        registerDynamicSlotPermissions();
        if (economyManager != null) economyManager.init();
    }

    /**
     * The bonus slot permissions come from the config map, so they cannot be listed
     * statically in plugin.yml. They are registered at runtime so permission plugins
     * (LuckPerms, PermissionsEx, ...) and /vault slots can discover them.
     */
    private void registerDynamicSlotPermissions() {
        PluginManager pluginManager = getServer().getPluginManager();
        Permission parent = pluginManager.getPermission("seasonvault.slots");
        if (parent == null) {
            parent = new Permission("seasonvault.slots", PermissionDefault.FALSE);
            parent.setDescription("Parent node for bonus vault slots.");
            pluginManager.addPermission(parent);
        }
        parent.getChildren().clear();
        for (Map.Entry<String, Integer> entry : configManager.getBonusPermissions().entrySet()) {
            Permission permission = pluginManager.getPermission(entry.getKey());
            if (permission == null) {
                permission = new Permission(entry.getKey(), PermissionDefault.FALSE);
                pluginManager.addPermission(permission);
            }
            permission.setDescription("Grants +" + entry.getValue() + " bonus vault slots.");
            parent.getChildren().put(entry.getKey(), true);
        }
        parent.recalculatePermissibles();
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public Messages getMessages() {
        return messages;
    }

    public LogManager getLogManager() {
        return logManager;
    }

    public StorageManager getStorageManager() {
        return storageManager;
    }

    public CustomItemManager getCustomItemManager() {
        return customItemManager;
    }

    public BlacklistManager getBlacklistManager() {
        return blacklistManager;
    }

    public EconomyManager getEconomyManager() {
        return economyManager;
    }

    public CooldownManager getCooldownManager() {
        return cooldownManager;
    }

    public VaultManager getVaultManager() {
        return vaultManager;
    }

    public VaultGuiManager getGuiManager() {
        return guiManager;
    }

    public BlockManager getBlockManager() {
        return blockManager;
    }
}
