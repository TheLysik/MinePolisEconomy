package ru.minepolis.economy;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Main entry point for the Paper server module.
 *
 * The Paper plugin is the authoritative owner of economy state and operations.
 */
public final class MinePolisEconomy extends JavaPlugin {

    private EconomySettings economySettings;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        try {
            economySettings = EconomySettings.load(this);
        } catch (IllegalArgumentException exception) {
            getLogger().severe("Invalid config.yml: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        getLogger().info("MinePolis Economy enabled.");
        getLogger().info("Currency: " + economySettings.currencyName()
                + " (" + economySettings.currencySymbol() + ")");
        getLogger().info("Starting balance: " + economySettings.startingBalance().toPlainString());
    }

    /**
     * Returns the validated economy settings loaded during plugin startup.
     */
    public EconomySettings getEconomySettings() {
        if (economySettings == null) {
            throw new IllegalStateException("Economy settings are not initialized.");
        }
        return economySettings;
    }

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args
    ) {
        if (!command.getName().equalsIgnoreCase("minepolis")) {
            return false;
        }

        sender.sendMessage("§d§lMinePolis §8» §fЭкономическая система находится в разработке.");
        return true;
    }
}
