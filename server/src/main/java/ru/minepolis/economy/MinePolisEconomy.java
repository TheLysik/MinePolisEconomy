package ru.minepolis.economy;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Main entry point for the Paper server module.
 *
 * Economy state and all sensitive operations will be owned by this plugin.
 */
public final class MinePolisEconomy extends JavaPlugin {

    @Override
    public void onEnable() {
        getLogger().info("MinePolis Economy foundation enabled.");
        getLogger().info("Database and economy services will be initialized in subsequent steps.");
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
