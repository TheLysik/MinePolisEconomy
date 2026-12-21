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
import ru.minepolis.economy.account.EconomyTransaction;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

/** Handles bounded balance/history requests and balance pushes. */
public final class EconomyPluginMessageListener implements PluginMessageListener, Listener {
    private static final long REQUEST_COOLDOWN_NANOS = 500_000_000L;
    private static final int HISTORY_PAGE_SIZE = 10;
    private final MinePolisEconomy plugin;
    private final ConcurrentHashMap<UUID, Long> lastRequests = new ConcurrentHashMap<>();

    public EconomyPluginMessageListener(MinePolisEconomy plugin) { this.plugin = plugin; }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!EconomyProtocol.REQUEST_CHANNEL.equals(channel) || message == null
                || message.length > EconomyProtocol.MAX_MESSAGE_SIZE) return;
        final EconomyMessage decoded;
        try { decoded = EconomyProtocol.decode(message); }
        catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("Rejected malformed economy message from " + player.getUniqueId());
            return;
        }
        if (!(decoded instanceof EconomyMessage.RequestBalance)
                && !(decoded instanceof EconomyMessage.RequestHistory)) return;

        UUID playerId = player.getUniqueId();
        long now = System.nanoTime();
        AtomicBoolean accepted = new AtomicBoolean();
        lastRequests.compute(playerId, (ignored, previous) -> {
            if (previous == null || now - previous >= REQUEST_COOLDOWN_NANOS) {
                accepted.set(true);
                return now;
            }
            return previous;
        });
        if (!accepted.get()) return;

        final AccountService service;
        try { service = plugin.getAccountService(); }
        catch (IllegalStateException exception) { sendError(player, "database_not_ready"); return; }

        if (decoded instanceof EconomyMessage.RequestBalance) {
            service.getOrCreateAccount(playerId).whenComplete((account, error) -> {
                if (error != null || account == null) {
                    if (error != null) plugin.getLogger().log(Level.WARNING, "Could not load account for " + playerId, error);
                    sendError(player, "account_unavailable");
                } else sendBalance(player, account);
            });
        } else if (decoded instanceof EconomyMessage.RequestHistory request) {
            int page = request.page();
            int offset;
            try { offset = Math.multiplyExact(page, HISTORY_PAGE_SIZE); }
            catch (ArithmeticException exception) { sendError(player, "invalid_history_page"); return; }
            service.findRecentTransactions(playerId, HISTORY_PAGE_SIZE + 1, offset).whenComplete((entries, error) -> {
                if (error != null || entries == null) {
                    if (error != null) plugin.getLogger().log(Level.WARNING, "Could not load history for " + playerId, error);
                    sendError(player, "history_unavailable");
                    return;
                }
                boolean hasNext = entries.size() > HISTORY_PAGE_SIZE;
                List<EconomyTransaction> pageEntries = entries.subList(0, Math.min(HISTORY_PAGE_SIZE, entries.size()));
                sendHistory(player, page, hasNext, pageEntries);
            });
        }
    }

    public void publishBalance(EconomyAccount account) {
        if (account == null) return;
        try {
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (!plugin.isEnabled()) return;
                Player player = plugin.getServer().getPlayer(account.playerId());
                if (player != null && player.isOnline())
                    player.sendPluginMessage(plugin, EconomyProtocol.RESPONSE_CHANNEL, encodeBalance(account));
            });
        } catch (RuntimeException exception) {
            if (plugin.isEnabled()) plugin.getLogger().log(Level.FINE, "Could not schedule balance update.", exception);
        }
    }

    private void sendHistory(Player player, int page, boolean hasNext, List<EconomyTransaction> transactions) {
        runOnMainThread(() -> {
            if (!player.isOnline()) return;
            List<EconomyMessage.TransactionEntry> entries = new ArrayList<>(transactions.size());
            for (EconomyTransaction transaction : transactions) {
                UUID otherId = transaction.counterpartyId();
                String otherName = otherId == null ? "Система"
                        : plugin.getServer().getOfflinePlayer(otherId).getName();
                if (otherName == null || otherName.isBlank()) otherName = "Неизвестный игрок";
                if (otherName.length() > 48) otherName = otherName.substring(0, 48);
                String reason = transaction.reason();
                if (reason == null || reason.isBlank()) reason = "Операция";
                if (reason.length() > 120) reason = reason.substring(0, 120);
                entries.add(new EconomyMessage.TransactionEntry(
                        transaction.type(), transaction.amount().stripTrailingZeros().toPlainString(),
                        transaction.balanceAfter().stripTrailingZeros().toPlainString(),
                        otherName, reason, transaction.createdAt().toEpochMilli()));
            }
            sendResponse(player, EconomyProtocol.encode(new EconomyMessage.HistoryResponse(page, hasNext, entries)));
        });
    }

    private void sendBalance(Player player, EconomyAccount account) { sendResponse(player, encodeBalance(account)); }

    private byte[] encodeBalance(EconomyAccount account) {
        EconomySettings settings = plugin.getEconomySettings();
        return EconomyProtocol.encode(new EconomyMessage.BalanceResponse(
                account.balance(), settings.currencyName(), settings.currencySymbol(), settings.decimalPlaces()));
    }

    private void sendError(Player player, String code) {
        sendResponse(player, EconomyProtocol.encode(new EconomyMessage.ErrorResponse(code)));
    }

    private void sendResponse(Player player, byte[] response) {
        runOnMainThread(() -> {
            if (plugin.isEnabled() && player.isOnline())
                player.sendPluginMessage(plugin, EconomyProtocol.RESPONSE_CHANNEL, response);
        });
    }

    private void runOnMainThread(Runnable task) {
        try {
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (plugin.isEnabled()) task.run();
            });
        } catch (RuntimeException exception) {
            if (plugin.isEnabled()) plugin.getLogger().log(Level.FINE, "Could not schedule economy response.", exception);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) { lastRequests.remove(event.getPlayer().getUniqueId()); }
}
