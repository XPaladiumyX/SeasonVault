package skyxnetwork.net.seasonvault.command;

import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import skyxnetwork.net.seasonvault.SeasonVault;
import skyxnetwork.net.seasonvault.util.ItemUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * /vault command tree:
 *
 * <pre>
 * /vault                        open own vault
 * /vault admin &lt;player&gt;        read-only inspection of another vault (admin)
 * /vault setblock               bind the targeted block as vault opener (admin)
 * /vault unsetblock             unbind the targeted block (admin)
 * /vault blocks list            list bound blocks (admin)
 * /vault blacklist add|remove   (un)blacklist the held item
 * /vault blacklist list         list blacklisted items
 * /vault clear &lt;player&gt;         clear a player's vault (admin)
 * /vault slots [player]         slot breakdown
 * /vault reload                 reload configuration (admin)
 * /vault help
 * </pre>
 */
public final class VaultCommand implements CommandExecutor, TabCompleter {

    private final SeasonVault plugin;

    public VaultCommand(SeasonVault plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            openOwn(sender);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "admin":
                if (args.length < 2) {
                    plugin.getMessages().send(sender, "unknown-subcommand");
                    return true;
                }
                plugin.getVaultManager().openAdmin(sender, args[1]);
                return true;
            case "setblock": {
                if (!sender.hasPermission("seasonvault.admin")) {
                    plugin.getMessages().send(sender, "no-permission");
                    return true;
                }
                if (!(sender instanceof Player player)) {
                    plugin.getMessages().send(sender, "player-only");
                    return true;
                }
                Block block = getTargetBlock(player);
                if (block == null) {
                    plugin.getMessages().send(player, "block-no-target");
                    return true;
                }
                plugin.getBlockManager().register(player, block);
                return true;
            }
            case "unsetblock": {
                if (!sender.hasPermission("seasonvault.admin")) {
                    plugin.getMessages().send(sender, "no-permission");
                    return true;
                }
                if (!(sender instanceof Player player)) {
                    plugin.getMessages().send(sender, "player-only");
                    return true;
                }
                Block block = getTargetBlock(player);
                if (block == null) {
                    plugin.getMessages().send(player, "block-no-target");
                    return true;
                }
                plugin.getBlockManager().unregister(player, block);
                return true;
            }
            case "blocks": {
                if (!sender.hasPermission("seasonvault.admin")) {
                    plugin.getMessages().send(sender, "no-permission");
                    return true;
                }
                if (args.length < 2) {
                    plugin.getMessages().send(sender, "blocks-usage");
                    return true;
                }
                switch (args[1].toLowerCase(Locale.ROOT)) {
                    case "list":
                        plugin.getBlockManager().list(sender);
                        return true;
                    case "particle": {
                        if (!(sender instanceof Player player)) {
                            plugin.getMessages().send(sender, "player-only");
                            return true;
                        }
                        Block block = getTargetBlock(player);
                        if (block == null) {
                            plugin.getMessages().send(player, "block-no-target");
                            return true;
                        }
                        if (args.length >= 3) {
                            plugin.getBlockManager().setParticle(player, block, args[2]);
                        } else {
                            plugin.getBlockManager().openPresetGui(player, block);
                        }
                        return true;
                    }
                    default:
                        plugin.getMessages().send(sender, "blocks-usage");
                        return true;
                }
            }
            case "blacklist":
                return handleBlacklist(sender, args);
            case "reload":
                if (!sender.hasPermission("seasonvault.admin")) {
                    plugin.getMessages().send(sender, "no-permission");
                    return true;
                }
                plugin.reloadAll();
                plugin.getMessages().send(sender, "reloaded");
                return true;
            case "clear":
                if (args.length < 2) {
                    plugin.getMessages().send(sender, "unknown-subcommand");
                    return true;
                }
                plugin.getVaultManager().clear(sender, args[1]);
                return true;
            case "slots":
                plugin.getVaultManager().showSlots(sender, args);
                return true;
            case "reclaim": {
                if (!(sender instanceof Player player)) {
                    plugin.getMessages().send(sender, "player-only");
                    return true;
                }
                plugin.getVaultManager().reclaimOverflow(player);
                return true;
            }
            case "help":
                sendHelp(sender);
                return true;
            default:
                plugin.getMessages().send(sender, "unknown-subcommand");
                return true;
        }
    }

    private void openOwn(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            plugin.getMessages().send(sender, "player-only");
            return;
        }
        plugin.getVaultManager().openOwn(player);
    }

    private boolean handleBlacklist(CommandSender sender, String[] args) {
        if (!sender.hasPermission("seasonvault.blacklist")) {
            plugin.getMessages().send(sender, "no-permission");
            return true;
        }
        if (args.length < 2) {
            plugin.getMessages().send(sender, "unknown-subcommand");
            return true;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "add":
            case "remove": {
                if (!(sender instanceof Player player)) {
                    plugin.getMessages().send(sender, "player-only");
                    return true;
                }
                ItemStack held = player.getInventory().getItemInMainHand();
                if (held.getType().isAir()) {
                    plugin.getMessages().send(player, "block-no-target");
                    return true;
                }
                boolean add = args[1].equalsIgnoreCase("add");
                Map<String, String> placeholders = new HashMap<>();
                placeholders.put("item", ItemUtil.describe(held, plugin.getCustomItemManager().getItemId(held)));
                if (add) {
                    boolean added = plugin.getBlacklistManager().add(held);
                    plugin.getMessages().send(player, added ? "blacklist-add" : "blacklist-already", placeholders);
                } else {
                    boolean removed = plugin.getBlacklistManager().remove(held);
                    plugin.getMessages().send(player, removed ? "blacklist-remove" : "blacklist-not-found", placeholders);
                }
                return true;
            }
            case "list": {
                Set<String> entries = plugin.getBlacklistManager().getEntries();
                if (entries.isEmpty()) {
                    plugin.getMessages().send(sender, "blacklist-empty");
                } else {
                    Map<String, String> placeholders = new HashMap<>();
                    placeholders.put("items", String.join(", ", entries));
                    plugin.getMessages().send(sender, "blacklist-list", placeholders);
                }
                return true;
            }
            default:
                plugin.getMessages().send(sender, "unknown-subcommand");
                return true;
        }
    }

    private void sendHelp(CommandSender sender) {
        plugin.getMessages().send(sender, "help-header");
        sendHelpLine(sender, "help-use", null);
        sendHelpLine(sender, "help-slots", "seasonvault.use");
        sendHelpLine(sender, "help-reclaim", "seasonvault.use");
        sendHelpLine(sender, "help-admin", "seasonvault.admin");
        sendHelpLine(sender, "help-setblock", "seasonvault.admin");
        sendHelpLine(sender, "help-unsetblock", "seasonvault.admin");
        sendHelpLine(sender, "help-blocks", "seasonvault.admin");
        sendHelpLine(sender, "help-clear", "seasonvault.admin");
        sendHelpLine(sender, "help-reload", "seasonvault.admin");
        sendHelpLine(sender, "help-blacklist", "seasonvault.blacklist");
    }

    private void sendHelpLine(CommandSender sender, String key, String permission) {
        if (permission == null || sender.hasPermission(permission)) {
            plugin.getMessages().send(sender, key);
        }
    }

    private Block getTargetBlock(Player player) {
        return player.getTargetBlockExact(8);
    }

    // ------------------------------------------------------------------- tabs

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();
        if (args.length == 1) {
            addIfPermitted(sender, completions, "admin", "seasonvault.admin");
            addIfPermitted(sender, completions, "setblock", "seasonvault.admin");
            addIfPermitted(sender, completions, "unsetblock", "seasonvault.admin");
            addIfPermitted(sender, completions, "blocks", "seasonvault.admin");
            addIfPermitted(sender, completions, "blacklist", "seasonvault.blacklist");
            addIfPermitted(sender, completions, "reload", "seasonvault.admin");
            addIfPermitted(sender, completions, "clear", "seasonvault.admin");
            addIfPermitted(sender, completions, "slots", "seasonvault.use");
            addIfPermitted(sender, completions, "reclaim", "seasonvault.use");
            completions.add("help");
            return filter(completions, args[0]);
        }
        if (args.length == 2) {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "admin":
                case "clear":
                case "slots":
                    for (Player player : Bukkit.getOnlinePlayers()) {
                        completions.add(player.getName());
                    }
                    break;
                case "blacklist":
                    completions.add("add");
                    completions.add("remove");
                    completions.add("list");
                    break;
                case "blocks":
                    completions.add("list");
                    completions.add("particle");
                    break;
                default:
                    break;
            }
            return filter(completions, args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("blocks")
                && args[1].equalsIgnoreCase("particle")) {
            completions.addAll(plugin.getBlockManager().getPresetNames());
            completions.add("reset");
            return filter(completions, args[2]);
        }
        return completions;
    }

    private void addIfPermitted(CommandSender sender, List<String> completions, String sub, String permission) {
        if (sender.hasPermission(permission)) {
            completions.add(sub);
        }
    }

    private List<String> filter(List<String> completions, String input) {
        String lower = input.toLowerCase(Locale.ROOT);
        completions.removeIf(value -> !value.toLowerCase(Locale.ROOT).startsWith(lower));
        return completions;
    }
}
