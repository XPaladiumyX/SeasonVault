package skyxnetwork.net.seasonvault.manager;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import skyxnetwork.net.seasonvault.SeasonVault;

/**
 * Economy integration through the Vault API (soft dependency).
 *
 * <p>IMPORTANT: this class references Vault classes and must never be loaded when
 * Vault is absent. {@link SeasonVault} only instantiates it after checking that the
 * Vault plugin is present, which keeps class loading lazy and safe.</p>
 */
public final class EconomyManager {

    private final SeasonVault plugin;
    private Economy economy;

    public EconomyManager(SeasonVault plugin) {
        this.plugin = plugin;
    }

    public void init() {
        RegisteredServiceProvider<Economy> provider =
                plugin.getServer().getServicesManager().getRegistration(Economy.class);
        economy = provider == null ? null : provider.getProvider();
        if (economy == null) {
            plugin.getLogger().warning("Vault economy not found. Economy features are disabled.");
        }
    }

    /**
     * Economy features are usable when Vault provides an economy AND config enables them.
     */
    public boolean isReady() {
        return economy != null && plugin.getConfigManager().isEconomyEnabled();
    }

    public double getOpenCost() {
        return plugin.getConfigManager().getEconomyOpenCost();
    }

    public double getDepositCost() {
        return plugin.getConfigManager().getEconomyDepositCost();
    }

    /**
     * Checks if the player can afford the vault open cost (0 cost = always true).
     */
    public boolean canChargeOpen(Player player) {
        if (!isReady() || getOpenCost() <= 0) return true;
        return economy.has(player, getOpenCost());
    }

    public void chargeOpen(Player player) {
        if (isReady() && getOpenCost() > 0) {
            economy.withdrawPlayer(player, getOpenCost());
        }
    }

    /**
     * Charges the deposit cost. Returns false (deposit blocked) when the player
     * cannot afford it.
     */
    public boolean chargeDeposit(Player player) {
        if (!isReady() || getDepositCost() <= 0) return true;
        if (!economy.has(player, getDepositCost())) return false;
        economy.withdrawPlayer(player, getDepositCost());
        return true;
    }

    public String format(double amount) {
        return economy == null ? String.format("%.2f", amount) : economy.format(amount);
    }
}
