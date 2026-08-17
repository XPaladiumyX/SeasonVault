package skyxnetwork.net.seasonvault.config;

import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import skyxnetwork.net.seasonvault.SeasonVault;
import skyxnetwork.net.seasonvault.util.TextUtil;

import java.io.File;
import java.util.Collections;
import java.util.Map;

/**
 * Central access to messages.yml. Every message is parsed as MiniMessage and
 * supports {placeholder} replacement.
 */
public final class Messages {

    private final SeasonVault plugin;
    private FileConfiguration config;

    public Messages(SeasonVault plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        this.config = YamlConfiguration.loadConfiguration(file);
    }

    public String getPrefix() {
        return config.getString("prefix", "");
    }

    public String getRaw(String key) {
        return config.getString(key, key);
    }

    public void send(CommandSender sender, String key) {
        send(sender, key, Collections.emptyMap());
    }

    public void send(CommandSender sender, String key, Map<String, String> placeholders) {
        // Explicit space between the prefix ("...»") and the message body, so the
        // output is always "SeasonVault » message" regardless of YAML trimming.
        Component component = TextUtil.parse(getPrefix() + " " + getRaw(key), placeholders);
        if (sender instanceof Player player) {
            player.sendMessage(component);
        } else {
            // Console cannot display MiniMessage components, so flatten to legacy colors.
            sender.sendMessage(TextUtil.toLegacy(component));
        }
    }
}
