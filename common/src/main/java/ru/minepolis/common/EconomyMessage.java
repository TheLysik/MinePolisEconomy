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
        EconomyMessage.RequestMetro,
        EconomyMessage.MetroResponse,
        EconomyMessage.RequestCosmetics,
        EconomyMessage.CosmeticsResponse,
        EconomyMessage.RequestCosmeticPurchase,
        EconomyMessage.RequestCosmeticEquip,
        EconomyMessage.RequestCosmeticUnequip,
        EconomyMessage.CosmeticActionResponse,
        EconomyMessage.RequestCosmeticPlayers,
        EconomyMessage.CosmeticPlayersResponse,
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


    record RequestMetro() implements EconomyMessage { }

    record MetroLineEntry(String id, String name, int color, String orientation) {
        public MetroLineEntry(String id, String name, int color) {
            this(id, name, color, "HORIZONTAL");
        }
        public MetroLineEntry {
            requireText(id, 32, "line id");
            requireText(name, 48, "line name");
            if (color < 0 || color > 0xFFFFFF) throw new IllegalArgumentException("Invalid metro line color.");
            orientation = Objects.requireNonNull(orientation, "orientation").toUpperCase(java.util.Locale.ROOT);
            if (!orientation.equals("HORIZONTAL") && !orientation.equals("VERTICAL"))
                throw new IllegalArgumentException("Invalid metro line orientation.");
        }
    }

    record MetroStationEntry(String lineId, String id, String name, int x, int y, int position) {
        public MetroStationEntry {
            requireText(lineId, 32, "line id");
            requireText(id, 32, "station id");
            requireText(name, 48, "station name");
            if (x < 0 || x > 1000 || y < 0 || y > 1000 || position < 0 || position > 10000)
                throw new IllegalArgumentException("Invalid metro station coordinates or position.");
        }
    }

    record MetroResponse(List<MetroLineEntry> lines, List<MetroStationEntry> stations) implements EconomyMessage {
        public MetroResponse {
            lines = List.copyOf(Objects.requireNonNull(lines, "lines"));
            stations = List.copyOf(Objects.requireNonNull(stations, "stations"));
            if (lines.size() > 32 || stations.size() > 256)
                throw new IllegalArgumentException("Metro scheme is too large.");
        }
    }


    record RequestCosmetics() implements EconomyMessage { }

    record CosmeticEntry(String id, String name, String description, String rarity,
                         String type, String model, int price) {
        public CosmeticEntry {
            requireText(id, 32, "cosmetic id");
            requireText(name, 48, "cosmetic name");
            requireText(description, 120, "cosmetic description");
            requireText(rarity, 16, "cosmetic rarity");
            requireText(type, 16, "cosmetic type");
            requireText(model, 32, "cosmetic model");
            if (price < 0 || price > 1_000_000) throw new IllegalArgumentException("Invalid cosmetic price.");
        }
    }

    record CosmeticsResponse(List<CosmeticEntry> items, List<String> owned, String equipped)
            implements EconomyMessage {
        public CosmeticsResponse {
            items = List.copyOf(Objects.requireNonNull(items, "items"));
            owned = List.copyOf(Objects.requireNonNull(owned, "owned"));
            if (items.size() > 64 || owned.size() > 64) throw new IllegalArgumentException("Cosmetic catalogue is too large.");
            if (equipped != null && equipped.length() > 32) throw new IllegalArgumentException("Invalid equipped cosmetic.");
        }
    }

    record RequestCosmeticPurchase(String cosmeticId) implements EconomyMessage {
        public RequestCosmeticPurchase { requireText(cosmeticId, 32, "cosmetic id"); }
    }

    record RequestCosmeticEquip(String cosmeticId) implements EconomyMessage {
        public RequestCosmeticEquip { requireText(cosmeticId, 32, "cosmetic id"); }
    }

    record RequestCosmeticUnequip() implements EconomyMessage { }

    record CosmeticActionResponse(String status, String cosmeticId) implements EconomyMessage {
        public CosmeticActionResponse {
            requireText(status, 32, "cosmetic status");
            if (cosmeticId != null && cosmeticId.length() > 32) throw new IllegalArgumentException("Invalid cosmetic id.");
        }
    }


    record RequestCosmeticPlayers() implements EconomyMessage { }

    record CosmeticPlayerEntry(UUID playerId, String cosmeticId) {
        public CosmeticPlayerEntry {
            Objects.requireNonNull(playerId, "playerId");
            requireText(cosmeticId, 32, "cosmetic id");
        }
    }

    record CosmeticPlayersResponse(List<CosmeticPlayerEntry> players) implements EconomyMessage {
        public CosmeticPlayersResponse {
            players = List.copyOf(Objects.requireNonNull(players, "players"));
            if (players.size() > 256) throw new IllegalArgumentException("Too many cosmetic players.");
        }
    }


    record RequestRestrictedOffers() implements EconomyMessage { }

    record RestrictedOfferEntry(UUID id, String cosmeticId, String title, String description,
                                 String rarity, String price, int totalSupply, int soldCount,
                                 String status, boolean cosmeticOwned, Integer ownedSerialNumber) {
        public RestrictedOfferEntry {
            Objects.requireNonNull(id, "id");
            requireText(cosmeticId, 32, "cosmetic id");
            requireText(title, 48, "offer title");
            requireText(description, 120, "offer description");
            requireText(rarity, 16, "offer rarity");
            requireText(price, 32, "offer price");
            requireText(status, 16, "offer status");
            if (new BigDecimal(price).signum() <= 0)
                throw new IllegalArgumentException("Offer price must be positive.");
            if (totalSupply < 1 || soldCount < 0 || soldCount > totalSupply)
                throw new IllegalArgumentException("Invalid restricted offer supply.");
            if (ownedSerialNumber != null && (ownedSerialNumber < 1 || ownedSerialNumber > totalSupply))
                throw new IllegalArgumentException("Invalid restricted offer serial number.");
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
                                            Integer serialNumber, BigDecimal balance) implements EconomyMessage {
        public RestrictedOfferPurchaseResponse {
            requireText(status, 32, "purchase status");
            Objects.requireNonNull(offerId, "offerId");
            if (serialNumber != null && serialNumber < 1)
                throw new IllegalArgumentException("Invalid purchase serial number.");
            if (balance != null && balance.signum() < 0)
                throw new IllegalArgumentException("Balance cannot be negative.");
            if ("SUCCESS".equals(status) && (serialNumber == null || balance == null))
                throw new IllegalArgumentException("Successful purchase requires serial and balance.");
        }
    }

    private static void requireText(String value, int maxLength, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank() || value.length() > maxLength) throw new IllegalArgumentException("Invalid " + name + ".");
    }
}
