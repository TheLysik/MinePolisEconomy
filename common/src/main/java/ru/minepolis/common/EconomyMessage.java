package ru.minepolis.common;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Messages exchanged by the Paper plugin and the NeoForge client. */
public sealed interface EconomyMessage permits
        EconomyMessage.RequestBalance,
        EconomyMessage.RequestHistory,
        EconomyMessage.RequestPlayers,
        EconomyMessage.PlayersResponse,
        EconomyMessage.RequestTransfer,
        EconomyMessage.TransferResponse,
        EconomyMessage.BalanceResponse,
        EconomyMessage.HistoryResponse,
        EconomyMessage.ErrorResponse {

    record RequestBalance() implements EconomyMessage { }

    record RequestHistory(int page) implements EconomyMessage {
        public RequestHistory {
            if (page < 0 || page > 10_000) throw new IllegalArgumentException("Invalid history page.");
        }
    }

    record RequestPlayers() implements EconomyMessage { }

    record PlayerEntry(UUID playerId, String name) {
        public PlayerEntry {
            Objects.requireNonNull(playerId, "playerId");
            requireText(name, 48, "player name");
        }
    }

    record PlayersResponse(List<PlayerEntry> players) implements EconomyMessage {
        public PlayersResponse {
            players = List.copyOf(Objects.requireNonNull(players, "players"));
            if (players.size() > 50) throw new IllegalArgumentException("Too many online players.");
        }
    }

    record RequestTransfer(UUID recipientId, String amount) implements EconomyMessage {
        public RequestTransfer {
            Objects.requireNonNull(recipientId, "recipientId");
            requireText(amount, 32, "amount");
            try {
                if (new BigDecimal(amount).signum() <= 0) throw new IllegalArgumentException("Amount must be positive.");
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("Invalid transfer amount.", exception);
            }
        }
    }

    record TransferResponse(String status, String recipientName, String amount) implements EconomyMessage {
        public TransferResponse {
            requireText(status, 32, "status");
            requireText(recipientName, 48, "recipientName");
            requireText(amount, 32, "amount");
        }
    }

    record BalanceResponse(BigDecimal balance, String currencyName, String currencySymbol, int decimalPlaces)
            implements EconomyMessage {
        public BalanceResponse {
            Objects.requireNonNull(balance, "balance");
            Objects.requireNonNull(currencyName, "currencyName");
            Objects.requireNonNull(currencySymbol, "currencySymbol");
            if (balance.signum() < 0) throw new IllegalArgumentException("Balance cannot be negative.");
            if (currencyName.isBlank() || currencyName.length() > 48) throw new IllegalArgumentException("Invalid currency name.");
            if (currencySymbol.isBlank() || currencySymbol.length() > 12) throw new IllegalArgumentException("Invalid currency symbol.");
            if (decimalPlaces < 0 || decimalPlaces > 4) throw new IllegalArgumentException("Invalid currency precision.");
            if (balance.stripTrailingZeros().scale() > decimalPlaces) throw new IllegalArgumentException("Balance exceeds currency precision.");
        }
    }

    record TransactionEntry(String type, String amount, String balanceAfter, String counterpartyName,
                            String reason, long createdAtEpochMilli) {
        public TransactionEntry {
            requireText(type, 32, "type");
            requireText(amount, 32, "amount");
            requireText(balanceAfter, 32, "balanceAfter");
            requireText(counterpartyName, 48, "counterpartyName");
            requireText(reason, 120, "reason");
            if (createdAtEpochMilli < 0) throw new IllegalArgumentException("Invalid transaction timestamp.");
            new BigDecimal(amount);
            new BigDecimal(balanceAfter);
        }
    }

    record HistoryResponse(int page, boolean hasNext, List<TransactionEntry> entries) implements EconomyMessage {
        public HistoryResponse {
            if (page < 0 || page > 10_000) throw new IllegalArgumentException("Invalid history page.");
            entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
            if (entries.size() > 10) throw new IllegalArgumentException("Too many history entries.");
        }
    }

    record ErrorResponse(String code) implements EconomyMessage {
        public ErrorResponse {
            requireText(code, 64, "code");
        }
    }

    private static void requireText(String value, int maxLength, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank() || value.length() > maxLength) throw new IllegalArgumentException("Invalid " + name + ".");
    }
}
