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
        EconomyMessage.RequestBankBalance,
        EconomyMessage.BankBalanceResponse,
        EconomyMessage.RequestBankOperation,
        EconomyMessage.BankOperationResponse,
        EconomyMessage.TransferResponse,
        EconomyMessage.BalanceResponse,
        EconomyMessage.HistoryResponse,
        EconomyMessage.ErrorResponse,
        EconomyMessage.RequestContracts,
        EconomyMessage.ContractsResponse,
        EconomyMessage.RequestCreateContract,
        EconomyMessage.RequestContractAction,
        EconomyMessage.ContractOperationResponse,
        EconomyMessage.RequestRestrictedOffers,
        EconomyMessage.RestrictedOffersResponse,
        EconomyMessage.RequestBuyRestrictedOffer,
        EconomyMessage.RestrictedOfferPurchaseResponse {

    record RequestBalance() implements EconomyMessage { }

    record RequestBankBalance() implements EconomyMessage { }

    record BankBalanceResponse(BigDecimal balance) implements EconomyMessage {
        public BankBalanceResponse {
            Objects.requireNonNull(balance, "balance");
            if (balance.signum() < 0) throw new IllegalArgumentException("Bank balance cannot be negative.");
        }
    }

    record RequestBankOperation(boolean deposit, String amount) implements EconomyMessage {
        public RequestBankOperation {
            requireText(amount, 32, "amount");
            try {
                if (new BigDecimal(amount).signum() <= 0) throw new IllegalArgumentException("Amount must be positive.");
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("Invalid bank amount.", exception);
            }
        }
    }

    record BankOperationResponse(String status, String amount, BigDecimal walletBalance,
                                 BigDecimal bankBalance) implements EconomyMessage {
        public BankOperationResponse {
            requireText(status, 32, "status");
            requireText(amount, 32, "amount");
            if (walletBalance != null && walletBalance.signum() < 0)
                throw new IllegalArgumentException("Wallet balance cannot be negative.");
            if (bankBalance != null && bankBalance.signum() < 0)
                throw new IllegalArgumentException("Bank balance cannot be negative.");
            if ("SUCCESS".equals(status) && (walletBalance == null || bankBalance == null))
                throw new IllegalArgumentException("Successful bank operation must include both balances.");
        }
    }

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


    record RequestContracts(int filter) implements EconomyMessage {
        public RequestContracts { if (filter < 0 || filter > 2) throw new IllegalArgumentException("Invalid contract filter."); }
    }
    record ContractEntry(UUID id, UUID creatorId, UUID workerId, String title, String description,
                         String reward, String status, String creatorName, String workerName, long createdAtEpochMilli) {
        public ContractEntry {
            Objects.requireNonNull(id, "id"); Objects.requireNonNull(creatorId, "creatorId");
            requireText(title, 80, "title"); requireText(description, 500, "description");
            requireText(reward, 32, "reward"); requireText(status, 16, "status");
            requireText(creatorName, 48, "creatorName");
            if (workerName != null && workerName.length() > 48) throw new IllegalArgumentException("Invalid worker name.");
            new BigDecimal(reward);
            if (createdAtEpochMilli < 0) throw new IllegalArgumentException("Invalid contract timestamp.");
        }
    }
    record ContractsResponse(int filter, List<ContractEntry> entries) implements EconomyMessage {
        public ContractsResponse {
            if (filter < 0 || filter > 2) throw new IllegalArgumentException("Invalid contract filter.");
            entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
            if (entries.size() > 20) throw new IllegalArgumentException("Too many contracts.");
        }
    }
    record RequestCreateContract(String title, String description, String reward) implements EconomyMessage {
        public RequestCreateContract {
            requireText(title, 80, "title"); requireText(description, 500, "description");
            requireText(reward, 32, "reward");
            if (new BigDecimal(reward).signum() <= 0) throw new IllegalArgumentException("Reward must be positive.");
        }
    }
    record RequestContractAction(UUID contractId, String action) implements EconomyMessage {
        public RequestContractAction { Objects.requireNonNull(contractId, "contractId"); requireText(action, 16, "action"); }
    }
    record ContractOperationResponse(String status, UUID contractId) implements EconomyMessage {
        public ContractOperationResponse { requireText(status, 32, "status"); Objects.requireNonNull(contractId, "contractId"); }
    }


    record RequestRestrictedOffers() implements EconomyMessage { }

    record RestrictedOfferEntry(UUID id, String cosmeticKey, String title, String description,
                                 String rarity, String price, int totalSupply, int soldCount,
                                 String status, Integer ownedSerialNumber) {
        public RestrictedOfferEntry {
            Objects.requireNonNull(id, "id");
            requireText(cosmeticKey, 64, "cosmeticKey");
            requireText(title, 80, "title");
            requireText(description, 240, "description");
            requireText(rarity, 24, "rarity");
            requireText(price, 32, "price");
            requireText(status, 16, "status");
            if (new BigDecimal(price).signum() <= 0)
                throw new IllegalArgumentException("Restricted offer price must be positive.");
            if (totalSupply < 1 || soldCount < 0 || soldCount > totalSupply)
                throw new IllegalArgumentException("Invalid restricted offer supply.");
            if (ownedSerialNumber != null && (ownedSerialNumber < 1 || ownedSerialNumber > totalSupply))
                throw new IllegalArgumentException("Invalid owned serial number.");
        }
    }

    record RestrictedOffersResponse(List<RestrictedOfferEntry> entries) implements EconomyMessage {
        public RestrictedOffersResponse {
            entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
            if (entries.size() > 20) throw new IllegalArgumentException("Too many restricted offers.");
        }
    }

    record RequestBuyRestrictedOffer(UUID offerId, UUID operationId) implements EconomyMessage {
        public RequestBuyRestrictedOffer {
            Objects.requireNonNull(offerId, "offerId");
            Objects.requireNonNull(operationId, "operationId");
        }
    }

    record RestrictedOfferPurchaseResponse(String status, UUID offerId,
                                            Integer serialNumber, BigDecimal balance)
            implements EconomyMessage {
        public RestrictedOfferPurchaseResponse {
            requireText(status, 32, "status");
            Objects.requireNonNull(offerId, "offerId");
            if (serialNumber != null && serialNumber < 1)
                throw new IllegalArgumentException("Invalid restricted offer serial number.");
            if (balance != null && balance.signum() < 0)
                throw new IllegalArgumentException("Balance cannot be negative.");
            if ("SUCCESS".equals(status) && (serialNumber == null || balance == null))
                throw new IllegalArgumentException("Successful purchase must include serial and balance.");
        }
    }

    private static void requireText(String value, int maxLength, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank() || value.length() > maxLength) throw new IllegalArgumentException("Invalid " + name + ".");
    }
}
