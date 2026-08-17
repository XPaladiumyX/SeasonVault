package skyxnetwork.net.seasonvault.manager;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import skyxnetwork.net.seasonvault.SeasonVault;
import skyxnetwork.net.seasonvault.hologram.Hologram;
import skyxnetwork.net.seasonvault.particle.ParticleEngine;
import skyxnetwork.net.seasonvault.particle.ParticleLayer;
import skyxnetwork.net.seasonvault.particle.ParticlePreset;
import skyxnetwork.net.seasonvault.particle.ParticlePresetLoader;
import skyxnetwork.net.seasonvault.util.TextUtil;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Manages the registered "vault opener" blocks (vanilla, ItemsAdder or Oraxen),
 * their animated particle presets and their holograms.
 *
 * <p>Bindings persist in vault-blocks.yml inside the plugin data folder, so they
 * survive season resets together with the plugin's other files. Each block can
 * have its own particle preset ("default" = config default-preset), chosen
 * in-game through /vault blocks particle.</p>
 */
public final class BlockManager {

    private static final String PRESET_KEY = "sv-preset";
    private static final String DEFAULT_PRESET = "default";

    private final SeasonVault plugin;
    private final HologramManager hologramManager;
    private final ParticlePresetLoader presetLoader;
    private final ParticleEngine particleEngine;
    private final Map<String, VaultBlock> blocks = new LinkedHashMap<>();
    private final Map<UUID, String> presetGuiBlocks = new HashMap<>();
    private int particleTaskId = -1;

    public BlockManager(SeasonVault plugin) {
        this.plugin = plugin;
        this.hologramManager = new HologramManager(plugin);
        this.presetLoader = new ParticlePresetLoader(plugin);
        this.particleEngine = new ParticleEngine(plugin, presetLoader);
    }

    public void init() {
        presetLoader.load();
        loadBlocks();
        startParticleTask();
    }

    public void shutdown() {
        cancelParticleTask();
        for (VaultBlock block : blocks.values()) {
            block.deleteHologram();
        }
        blocks.clear();
        presetGuiBlocks.clear();
    }

    public void reload() {
        cancelParticleTask();
        for (VaultBlock block : blocks.values()) {
            block.deleteHologram();
        }
        blocks.clear();
        presetGuiBlocks.clear();
        presetLoader.load();
        loadBlocks();
        startParticleTask();
    }

    // ----------------------------------------------------------------- loading

    private void loadBlocks() {
        File file = new File(plugin.getDataFolder(), "vault-blocks.yml");
        if (!file.exists()) {
            plugin.saveResource("vault-blocks.yml", false);
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (Object raw : yaml.getList("blocks", new ArrayList<>())) {
            if (!(raw instanceof Map<?, ?> map)) continue;
            try {
                String world = String.valueOf(map.get("world"));
                int x = Integer.parseInt(String.valueOf(map.get("x")));
                int y = Integer.parseInt(String.valueOf(map.get("y")));
                int z = Integer.parseInt(String.valueOf(map.get("z")));
                String type = String.valueOf(map.get("type"));
                String particle = map.get("particle") == null ? DEFAULT_PRESET
                        : String.valueOf(map.get("particle"));
                VaultBlock block = new VaultBlock(world, x, y, z, type, particle);
                blocks.put(block.key(), block);
                plugin.getServer().getScheduler().runTaskLater(plugin, block::spawnHologram, 40L);
                if (!type.startsWith("vanilla:")) {
                    String prefix = type.substring(0, type.indexOf(':'));
                    if (!plugin.getCustomItemManager().hasProvider(prefix)) {
                        plugin.getLogger().warning("Vault block " + block.key()
                                + " uses " + type + " but the provider plugin (" + prefix
                                + ") is not installed; it will never match until it is.");
                    }
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Skipping unreadable vault block entry.", e);
            }
        }
    }

    private void persist() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (VaultBlock block : blocks.values()) {
            Map<String, Object> map = new HashMap<>();
            map.put("world", block.world);
            map.put("x", block.x);
            map.put("y", block.y);
            map.put("z", block.z);
            map.put("type", block.type);
            map.put("particle", block.particle);
            list.add(map);
        }
        File file = new File(plugin.getDataFolder(), "vault-blocks.yml");
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("blocks", list);
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save vault-blocks.yml", e);
        }
    }

    // --------------------------------------------------------------- commands

    /**
     * /vault setblock: binds the block the admin is looking at.
     */
    public void register(Player admin, Block block) {
        String key = key(block);
        if (blocks.containsKey(key)) {
            plugin.getMessages().send(admin, "block-already");
            return;
        }
        String type = detectType(block);
        if (!isAllowed(type)) {
            plugin.getMessages().send(admin, "block-not-allowed");
            return;
        }
        VaultBlock vaultBlock = new VaultBlock(block.getWorld().getName(), block.getX(),
                block.getY(), block.getZ(), type, DEFAULT_PRESET);
        vaultBlock.spawnHologram();
        blocks.put(key, vaultBlock);
        persist();
        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("world", vaultBlock.world);
        placeholders.put("x", String.valueOf(vaultBlock.x));
        placeholders.put("y", String.valueOf(vaultBlock.y));
        placeholders.put("z", String.valueOf(vaultBlock.z));
        placeholders.put("block", type);
        plugin.getMessages().send(admin, "block-set", placeholders);
    }

    /**
     * /vault unsetblock: unbinds the block the admin is looking at.
     */
    public void unregister(Player admin, Block block) {
        VaultBlock removed = blocks.remove(key(block));
        if (removed == null) {
            plugin.getMessages().send(admin, "block-not-found");
            return;
        }
        removed.deleteHologram();
        persist();
        plugin.getMessages().send(admin, "block-unset");
    }

    public void list(CommandSender sender) {
        if (blocks.isEmpty()) {
            plugin.getMessages().send(sender, "block-list-empty");
            return;
        }
        List<String> lines = new ArrayList<>();
        for (VaultBlock block : blocks.values()) {
            String particle = DEFAULT_PRESET.equals(block.particle)
                    ? DEFAULT_PRESET : block.particle;
            lines.add(block.world + " " + block.x + ", " + block.y + ", " + block.z
                    + " (" + block.type + ") [particle: " + particle + "]");
        }
        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("items", String.join(", ", lines));
        plugin.getMessages().send(sender, "block-list", placeholders);
    }

    // ------------------------------------------------------------- particles

    /**
     * /vault blocks particle &lt;preset&gt;: applies a preset to the targeted block.
     * "reset" or "default" restores the config default.
     */
    public void setParticle(Player admin, Block block, String presetName) {
        VaultBlock vaultBlock = blocks.get(key(block));
        if (vaultBlock == null) {
            plugin.getMessages().send(admin, "block-not-found");
            return;
        }
        applyPreset(admin, vaultBlock, presetName);
    }

    /**
     * /vault blocks particle (no argument): opens the preset picker GUI.
     */
    public void openPresetGui(Player admin, Block block) {
        String key = key(block);
        if (!blocks.containsKey(key)) {
            plugin.getMessages().send(admin, "block-not-found");
            return;
        }
        List<String> names = new ArrayList<>();
        names.add("simple");
        names.addAll(presetLoader.getNames());
        int size = (int) Math.min(54, Math.ceil((names.size() + 1) / 9.0) * 9);
        Inventory inventory = Bukkit.createInventory(null, size,
                TextUtil.parse(plugin.getMessages().getRaw("particle-gui-title")));
        for (String name : names) {
            inventory.addItem(buildPresetItem(name));
        }
        inventory.addItem(buildDefaultItem());
        presetGuiBlocks.put(admin.getUniqueId(), key);
        admin.openInventory(inventory);
    }

    private ItemStack buildPresetItem(String name) {
        ParticlePreset preset = presetLoader.get(name);
        if (preset == null) return null;
        ItemStack item = new ItemStack(preset.getIcon());
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.parse(preset.getDisplayName()));
            List<Component> lore = new ArrayList<>();
            for (ParticleLayer layer : preset.getLayers()) {
                lore.add(TextUtil.parse("<gray>Shape: <white>" + layer.getShape().name()
                        + "</white> Particle: <white>" + layer.getParticle().name() + "</white></gray>"));
            }
            lore.add(TextUtil.parse(plugin.getMessages().getRaw("particle-gui-apply")));
            meta.lore(lore);
            meta.getPersistentDataContainer().set(new NamespacedKey(plugin, PRESET_KEY),
                    PersistentDataType.STRING, name);
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack buildDefaultItem() {
        ItemStack item = new ItemStack(Material.BARRIER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.parse(plugin.getMessages().getRaw("particle-gui-default")));
            meta.getPersistentDataContainer().set(new NamespacedKey(plugin, PRESET_KEY),
                    PersistentDataType.STRING, DEFAULT_PRESET);
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * Click handler for the preset picker GUI. Returns true when consumed.
     */
    public boolean handlePresetGuiClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return false;
        String blockKey = presetGuiBlocks.get(player.getUniqueId());
        if (blockKey == null) return false;
        event.setCancelled(true);
        if (event.getRawSlot() >= event.getView().getTopInventory().getSize()) return true;
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return true;
        String presetName = clicked.getItemMeta().getPersistentDataContainer()
                .get(new NamespacedKey(plugin, PRESET_KEY), PersistentDataType.STRING);
        if (presetName == null) return true;
        VaultBlock vaultBlock = blocks.get(blockKey);
        presetGuiBlocks.remove(player.getUniqueId());
        player.closeInventory();
        if (vaultBlock != null) {
            applyPreset(player, vaultBlock, presetName);
        }
        return true;
    }

    public boolean isPresetGui(UUID viewer) {
        return presetGuiBlocks.containsKey(viewer);
    }

    public void handlePresetGuiClose(Player player) {
        presetGuiBlocks.remove(player.getUniqueId());
    }

    public List<String> getPresetNames() {
        List<String> names = new ArrayList<>();
        names.add("simple");
        names.addAll(presetLoader.getNames());
        return names;
    }

    private void applyPreset(Player admin, VaultBlock vaultBlock, String presetName) {
        String normalized = (presetName == null || presetName.isEmpty()
                || presetName.equalsIgnoreCase("reset"))
                ? DEFAULT_PRESET : presetName.toLowerCase(Locale.ROOT);
        Map<String, String> placeholders = new HashMap<>();
        if (DEFAULT_PRESET.equals(normalized)) {
            vaultBlock.particle = DEFAULT_PRESET;
            persist();
            ParticlePreset resolved = particleEngine.resolve(vaultBlock.particle);
            placeholders.put("preset", resolved == null ? "?"
                    : plugin.getConfigManager().getVaultBlockDefaultPreset());
            plugin.getMessages().send(admin, "block-particle-reset", placeholders);
            return;
        }
        if (presetLoader.get(normalized) == null) {
            placeholders.put("preset", presetName);
            plugin.getMessages().send(admin, "block-particle-invalid", placeholders);
            return;
        }
        vaultBlock.particle = normalized;
        persist();
        placeholders.put("preset", normalized);
        plugin.getMessages().send(admin, "block-particle-set", placeholders);
    }

    // -------------------------------------------------------------- detection

    /**
     * Detects what a block is: custom plugin block (itemsadder:/oraxen:) or vanilla.
     */
    public String detectType(Block block) {
        String customId = plugin.getCustomItemManager().getBlockId(block);
        if (customId != null) return customId;
        return "vanilla:" + block.getType().name();
    }

    /**
     * Whether a block is a bound vault block that still matches its type. Custom
     * types are re-detected on every interaction so moving/breaking/replacing the
     * block automatically invalidates the binding.
     */
    public boolean isVaultBlock(Block block) {
        VaultBlock vaultBlock = blocks.get(key(block));
        if (vaultBlock == null) return false;
        if (vaultBlock.type.startsWith("vanilla:")) {
            String material = vaultBlock.type.substring("vanilla:".length());
            return material.equalsIgnoreCase(block.getType().name());
        }
        String customId = plugin.getCustomItemManager().getBlockId(block);
        return customId != null && customId.equalsIgnoreCase(vaultBlock.type);
    }

    private boolean isAllowed(String type) {
        List<String> allowed = plugin.getConfigManager().getVaultBlockAllowedTypes();
        if (allowed.isEmpty()) return true;
        String suffix = type.contains(":") ? type.substring(type.indexOf(':') + 1) : type;
        for (String entry : allowed) {
            if (entry.equalsIgnoreCase(type) || entry.equalsIgnoreCase(suffix)) {
                return true;
            }
        }
        return false;
    }

    private String key(Block block) {
        return block.getWorld().getName() + "," + block.getX() + "," + block.getY() + "," + block.getZ();
    }

    // ------------------------------------------------------------ engine task

    private void startParticleTask() {
        cancelParticleTask();
        if (!plugin.getConfigManager().isVaultBlockParticlesEnabled()) return;
        long interval = plugin.getConfigManager().getVaultBlockParticleInterval();
        particleTaskId = plugin.getServer().getScheduler()
                .runTaskTimer(plugin, this::tickParticles, 1L, interval).getTaskId();
    }

    private void cancelParticleTask() {
        if (particleTaskId != -1) {
            plugin.getServer().getScheduler().cancelTask(particleTaskId);
            particleTaskId = -1;
        }
    }

    private void tickParticles() {
        particleEngine.advance();
        for (VaultBlock block : blocks.values()) {
            World world = plugin.getServer().getWorld(block.world);
            if (world == null) continue;
            particleEngine.render(world, block.x, block.y, block.z, block.particle);
        }
    }

    // ------------------------------------------------------------------ entry

    private final class VaultBlock {
        final String world;
        final int x;
        final int y;
        final int z;
        final String type;
        String particle;
        Hologram hologram;

        VaultBlock(String world, int x, int y, int z, String type, String particle) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.type = type;
            this.particle = particle;
        }

        String key() {
            return world + "," + x + "," + y + "," + z;
        }

        void spawnHologram() {
            World world = plugin.getServer().getWorld(this.world);
            if (world == null) return;
            hologram = hologramManager.create(new Location(world, x, y, z));
        }

        void deleteHologram() {
            if (hologram != null) {
                hologram.delete();
                hologram = null;
            }
        }
    }
}
