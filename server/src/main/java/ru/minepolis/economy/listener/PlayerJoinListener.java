package ru.minepolis.economy.listener;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import ru.minepolis.economy.MinePolisEconomy;
import ru.minepolis.economy.account.EconomyAccount;

import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.logging.Level;

/**
 * Loads or creates a player's economy account when they join the server.
 */
public final class PlayerJoinListener implements Listener {

    private final MinePolisEconomy plugin;

    public PlayerJoinListener(MinePolisEconomy plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        loadAccount(event.getPlayer().getUniqueId());
    }

    /**
     * Also used during database startup for players who joined before the
     * account service became available.
     */
    public void loadAccount(UUID playerId) {
        try {
            plugin.getAccountService().getOrCreateAccount(playerId)
                    .whenComplete((account, error) -> handleResult(playerId, account, error));
        } catch (RuntimeException exception) {
            plugin.getLogger().log(
                    Level.SEVERE,
                    "Could not start account loading for player " + playerId + ".",
                    exception
            );
        }
    }

    private void handleResult(UUID playerId, EconomyAccount account, Throwable error) {
        if (error != null) {
            Throwable cause = unwrap(error);
            plugin.getLogger().log(
                    Level.SEVERE,
                    "Could not load or create economy account for player " + playerId + ".",
                    cause
            );
            return;
        }

        plugin.getLogger().fine(
                "Economy account is ready for player " + playerId
                        + " with balance " + account.balance().toPlainString() + "."
        );
    }

    private static Throwable unwrap(Throwable throwable) {
        Throwable current = throwable;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }
}
