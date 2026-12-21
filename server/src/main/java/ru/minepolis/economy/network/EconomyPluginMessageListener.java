package ru.minepolis.economy.network;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.messaging.PluginMessageListener;
import ru.minepolis.common.EconomyMessage;
import ru.minepolis.common.EconomyProtocol;
import ru.minepolis.economy.EconomySettings;
import ru.minepolis.economy.MinePolisEconomy;
import ru.minepolis.economy.account.AccountService;
import ru.minepolis.economy.account.EconomyAccount;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

/** Handles balance requests and pushes authoritative balance updates to NeoForge clients. */
public final class EconomyPluginMessageListener implements PluginMessageListener, Listener {

    private static final long REQUEST_COOLDOWN_NANOS = 750_000_000L;

    private final MinePolisEconomy plugin;
    private final ConcurrentHashMap<UUID, Long> lastBalanceRequests = new ConcurrentHashMap<>();

    public EconomyPluginMessageListener(MinePolisEconomy plugin) {
        this.plugin = plugin;
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!EconomyProtocol.REQUEST_CHANNEL.equals(channel)
                || message == null
                || message.length > EconomyProtocol.MAX_MESSAGE_SIZE) {
            return;
        }

        final EconomyMessage decoded;
        try {
            decoded = EconomyProtocol.decode(message);
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("Rejected malformed economy message from " + player.getUniqueId());
            return;
        }

        if (!(decoded instanceof EconomyMessage.RequestBalance)) {
            return;
        }

        UUID playerId = player.getUniqueId();
        long now = System.nanoTime();
        AtomicBoolean accepted = new AtomicBoolean();

        lastBalanceRequests.compute(playerId, (ignored, previous) -> {
            if (previous == null || now - previous >= REQUEST_COOLDOWN_NANOS) {
                accepted.set(true);
                return now;
            }
            return previous;
        });

        if (!accepted.get()) {
            return;
        }

        final AccountService accountService;
        try {
            accountService = plugin.getAccountService();
        } catch (IllegalStateException exception) {
            sendError(player, "database_not_ready");
            return;
        }

        accountService.getOrCreateAccount(playerId).whenComplete((account, error) -> {
            if (error != null || account == null) {
                if (error != null) {
                    plugin.getLogger().log(Level.WARNING,
                            "Could not load account for " + playerId, error);
                }
                sendError(player, "account_unavailable");
                return;
            }
            sendBalance(player, account);
        });
    }

    /**
     * Called after a successful account mutation. The lookup and packet send
     * are scheduled on the server thread; offline players simply receive no push.
     */
    public void publishBalance(EconomyAccount account) {
        if (account == null) {
            return;
        }

        try {
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (!plugin.isEnabled()) {
                    return;
                }
                Player player = plugin.getServer().getPlayer(account.playerId());
                if (player != null && player.isOnline()) {
                    player.sendPluginMessage(
                            plugin,
                            EconomyProtocol.RESPONSE_CHANNEL,
                            encodeBalance(account)
                    );
                }
            });
        } catch (RuntimeException exception) {
            if (plugin.isEnabled()) {
                plugin.getLogger().log(Level.FINE,
                        "Could not schedule balance update for " + account.playerId(), exception);
            }
        }
    }

    private void sendBalance(Player player, EconomyAccount account) {
        sendResponse(player, encodeBalance(account));
    }

    private byte[] encodeBalance(EconomyAccount account) {
        EconomySettings settings = plugin.getEconomySettings();
        EconomyMessage response = new EconomyMessage.BalanceResponse(
                account.balance(),
                settings.currencyName(),
                settings.currencySymbol(),
                settings.decimalPlaces()
        );
        return EconomyProtocol.encode(response);
    }

    private void sendError(Player player, String code) {
        sendResponse(player, EconomyProtocol.encode(new EconomyMessage.ErrorResponse(code)));
    }

    private void sendResponse(Player player, byte[] response) {
        try {
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (!plugin.isEnabled() || !player.isOnline()) {
                    return;
                }
                player.sendPluginMessage(plugin, EconomyProtocol.RESPONSE_CHANNEL, response);
            });
        } catch (RuntimeException exception) {
            if (plugin.isEnabled()) {
                plugin.getLogger().log(Level.FINE,
                        "Could not schedule economy response for " + player.getUniqueId(), exception);
            }
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        lastBalanceRequests.remove(event.getPlayer().getUniqueId());
    }
}
