package ru.minepolis.client.network;

import ru.minepolis.common.EconomyMessage;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class EconomyClientState {
    private static Status status = Status.IDLE;
    private static BigDecimal balance;
    private static String currencyName = "Арконы";
    private static String currencySymbol = "✦";
    private static int decimalPlaces = 2;
    private static String errorCode;
    private static HistoryStatus historyStatus = HistoryStatus.IDLE;
    private static List<EconomyMessage.TransactionEntry> history = List.of();
    private static int historyPage;
    private static boolean historyHasNext;
    private static PlayersStatus playersStatus = PlayersStatus.IDLE;
    private static List<EconomyMessage.PlayerEntry> onlinePlayers = List.of();
    private static TransferStatus transferStatus = TransferStatus.IDLE;
    private static String transferCode;
    private static String transferRecipient;
    private static String transferAmount;
    private static BankStatus bankStatus = BankStatus.IDLE;
    private static BigDecimal bankBalance;
    private static BankOperationStatus bankOperationStatus = BankOperationStatus.IDLE;
    private static String bankOperationCode;
    private static String bankOperationAmount;
    private static ContractsStatus contractsStatus = ContractsStatus.IDLE;
    private static List<EconomyMessage.ContractEntry> contracts = List.of();
    private static int contractFilter;
    private static String contractOperationCode;
    private static MetroStatus metroStatus = MetroStatus.IDLE;
    private static List<EconomyMessage.MetroLineEntry> metroLines = List.of();
    private static List<EconomyMessage.MetroStationEntry> metroStations = List.of();
    private static String metroError;
    private static CosmeticsStatus cosmeticsStatus = CosmeticsStatus.IDLE;
    private static List<EconomyMessage.CosmeticEntry> cosmetics = List.of();
    private static List<String> ownedCosmetics = List.of();
    private static String equippedCosmetic;
    private static String cosmeticActionCode;
    private static String cosmeticActionItem;
    private static RestrictedOffersStatus restrictedOffersStatus = RestrictedOffersStatus.IDLE;
    private static List<EconomyMessage.RestrictedOfferEntry> restrictedOffers = List.of();
    private static String restrictedOfferPurchaseStatus;
    private static UUID restrictedOfferPurchaseId;
    private static Integer restrictedOfferSerial;
    private static BigDecimal restrictedOfferPurchaseBalance;
    private static Map<UUID, String> equippedPlayers = Map.of();


    private EconomyClientState() { }
    public static void setCosmeticsLoading() { cosmeticsStatus = CosmeticsStatus.LOADING; }
    public static void setCosmetics(EconomyMessage.CosmeticsResponse response) {
        cosmetics = List.copyOf(response.items()); ownedCosmetics = List.copyOf(response.owned());
        equippedCosmetic = response.equipped(); cosmeticsStatus = CosmeticsStatus.READY;
    }
    public static void setCosmeticsError(String code) { cosmeticsStatus = CosmeticsStatus.ERROR; cosmeticActionCode = code; }
    public static void setCosmeticAction(String code, String item) { cosmeticActionCode = code; cosmeticActionItem = item; }
    public static void setEquippedPlayers(EconomyMessage.CosmeticPlayersResponse response) {
        java.util.Map<UUID, String> values = new java.util.HashMap<>();
        for (EconomyMessage.CosmeticPlayerEntry entry : response.players()) values.put(entry.playerId(), entry.cosmeticId());
        equippedPlayers = Map.copyOf(values);
    }
    public static CosmeticsStatus cosmeticsStatus() { return cosmeticsStatus; }
    public static List<EconomyMessage.CosmeticEntry> cosmetics() { return cosmetics; }
    public static List<String> ownedCosmetics() { return ownedCosmetics; }
    public static String equippedCosmetic() { return equippedCosmetic; }
    public static String cosmeticActionCode() { return cosmeticActionCode; }
    public static String cosmeticActionItem() { return cosmeticActionItem; }
    public static Map<UUID, String> equippedPlayers() { return equippedPlayers; }
    public enum CosmeticsStatus { IDLE, LOADING, READY, ERROR }
    public static void setMetroLoading() { metroStatus = MetroStatus.LOADING; metroError = null; }
    public static void setMetro(EconomyMessage.MetroResponse response) {
        metroLines = List.copyOf(response.lines()); metroStations = List.copyOf(response.stations());
        metroStatus = MetroStatus.READY; metroError = null;
    }
    public static void setMetroError(String code) { metroStatus = MetroStatus.ERROR; metroError = code; }
    public static MetroStatus metroStatus() { return metroStatus; }
    public static List<EconomyMessage.MetroLineEntry> metroLines() { return metroLines; }
    public static List<EconomyMessage.MetroStationEntry> metroStations() { return metroStations; }
    public static String metroError() { return metroError; }

    public static void setLoading() { status = Status.LOADING; balance = null; errorCode = null; }
    public static void setBalance(BigDecimal value, String name, String symbol, int places) {
        balance = value; currencyName = name; currencySymbol = symbol; decimalPlaces = places;
        errorCode = null; status = Status.READY;
    }
    public static void setError(String code) { balance = null; errorCode = code; status = Status.ERROR; }
    public static void setHistoryLoading(int page) { historyStatus = HistoryStatus.LOADING; historyPage = page; }
    public static void setHistory(List<EconomyMessage.TransactionEntry> entries, int page, boolean hasNext) {
        history = List.copyOf(entries); historyPage = page; historyHasNext = hasNext;
        historyStatus = HistoryStatus.READY;
    }
    public static void setHistoryError(String code) { history = List.of(); errorCode = code; historyStatus = HistoryStatus.ERROR; }
    public static void setPlayersLoading() { playersStatus = PlayersStatus.LOADING; }
    public static void setOnlinePlayers(List<EconomyMessage.PlayerEntry> players) {
        onlinePlayers = List.copyOf(players); playersStatus = PlayersStatus.READY;
    }
    public static void setPlayersError() { playersStatus = PlayersStatus.ERROR; }
    public static void setTransferPending() { transferStatus = TransferStatus.PENDING; transferCode = null; }
    public static void setTransferResult(String code, String recipient, String amount) {
        transferCode = code; transferRecipient = recipient; transferAmount = amount;
        transferStatus = "SUCCESS".equals(code) ? TransferStatus.SUCCESS : TransferStatus.ERROR;
    }
    public static void setTransferError(String code) {
        transferCode = code; transferStatus = TransferStatus.ERROR;
    }
    public static void setBankLoading() {
        bankStatus = BankStatus.LOADING;
        bankOperationStatus = BankOperationStatus.IDLE;
        bankOperationCode = null;
        bankOperationAmount = null;
    }
    public static void setBankBalance(BigDecimal value) {
        bankBalance = value;
        bankStatus = BankStatus.READY;
    }
    public static void setBankError(String code) {
        errorCode = code;
        bankStatus = BankStatus.ERROR;
    }
    public static void setBankOperationPending(String amount) {
        bankOperationStatus = BankOperationStatus.PENDING;
        bankOperationAmount = amount;
        bankOperationCode = null;
    }
    public static void setBankOperationResult(String resultStatus, String amount,
                                               BigDecimal wallet, BigDecimal bank) {
        bankOperationCode = resultStatus;
        bankOperationAmount = amount;
        bankOperationStatus = "SUCCESS".equals(resultStatus)
                ? BankOperationStatus.SUCCESS : BankOperationStatus.ERROR;
        if (bank != null) setBankBalance(bank);
        if (wallet != null) {
            balance = wallet;
            status = Status.READY;
            errorCode = null;
        }
    }
    public static void setBankOperationError(String code) {
        bankOperationCode = code;
        bankOperationStatus = BankOperationStatus.ERROR;
    }
    public static void resetTransfer() {
        transferStatus = TransferStatus.IDLE; transferCode = null;
        transferRecipient = null; transferAmount = null;
    }
    public static void reset() {
        balance = null; errorCode = null; status = Status.IDLE;
        history = List.of(); historyPage = 0; historyHasNext = false; historyStatus = HistoryStatus.IDLE;
        onlinePlayers = List.of(); playersStatus = PlayersStatus.IDLE; resetTransfer();
        bankStatus = BankStatus.IDLE; bankBalance = null;
        bankOperationStatus = BankOperationStatus.IDLE; bankOperationCode = null; bankOperationAmount = null;
        contracts = List.of(); contractsStatus = ContractsStatus.IDLE; contractFilter = 0; contractOperationCode = null;
        metroLines = List.of(); metroStations = List.of(); metroStatus = MetroStatus.IDLE; metroError = null;
        cosmeticsStatus = CosmeticsStatus.IDLE; cosmetics = List.of(); ownedCosmetics = List.of();
        equippedCosmetic = null; cosmeticActionCode = null; cosmeticActionItem = null; equippedPlayers = Map.of();
        restrictedOffersStatus = RestrictedOffersStatus.IDLE; restrictedOffers = List.of();
        restrictedOfferPurchaseStatus = null; restrictedOfferPurchaseId = null;
        restrictedOfferSerial = null; restrictedOfferPurchaseBalance = null;
    }

    public static void setContractsLoading(int filter) {
        contractFilter = filter; contractsStatus = ContractsStatus.LOADING; contractOperationCode = null;
    }
    public static void setContracts(List<EconomyMessage.ContractEntry> value, int filter) {
        contracts = List.copyOf(value); contractFilter = filter; contractsStatus = ContractsStatus.READY;
    }
    public static void setContractsError(String code) {
        contractOperationCode = code; contractsStatus = ContractsStatus.ERROR;
    }
    public static void setContractOperation(String code) { contractOperationCode = code; }
    public static ContractsStatus contractsStatus() { return contractsStatus; }
    public static List<EconomyMessage.ContractEntry> contracts() { return contracts; }
    public static int contractFilter() { return contractFilter; }
    public static String contractOperationCode() { return contractOperationCode; }


    public static void setRestrictedOffersLoading() {
        restrictedOffersStatus = RestrictedOffersStatus.LOADING;
    }
    public static void setRestrictedOffers(List<EconomyMessage.RestrictedOfferEntry> entries) {
        restrictedOffers = List.copyOf(entries);
        restrictedOffersStatus = RestrictedOffersStatus.READY;
    }
    public static void setRestrictedOffersError(String code) {
        restrictedOffersStatus = RestrictedOffersStatus.ERROR;
        restrictedOfferPurchaseStatus = code;
    }
    public static void setRestrictedOfferPurchasePending(UUID offerId) {
        restrictedOfferPurchaseId = offerId;
        restrictedOfferPurchaseStatus = "PENDING";
        restrictedOfferSerial = null;
        restrictedOfferPurchaseBalance = null;
    }
    public static void setRestrictedOfferPurchaseResult(String code, UUID offerId,
                                                         Integer serial, BigDecimal newBalance) {
        restrictedOfferPurchaseStatus = code;
        restrictedOfferPurchaseId = offerId;
        restrictedOfferSerial = serial;
        restrictedOfferPurchaseBalance = newBalance;
        if (newBalance != null) {
            balance = newBalance;
            status = Status.READY;
            errorCode = null;
        }
    }
    public static RestrictedOffersStatus restrictedOffersStatus() { return restrictedOffersStatus; }
    public static List<EconomyMessage.RestrictedOfferEntry> restrictedOffers() { return restrictedOffers; }
    public static String restrictedOfferPurchaseStatus() { return restrictedOfferPurchaseStatus; }
    public static UUID restrictedOfferPurchaseId() { return restrictedOfferPurchaseId; }
    public static Integer restrictedOfferSerial() { return restrictedOfferSerial; }
    public static BigDecimal restrictedOfferPurchaseBalance() { return restrictedOfferPurchaseBalance; }

    public static Status status() { return status; }
    public static BigDecimal balance() { return balance; }
    public static String currencyName() { return currencyName; }
    public static String currencySymbol() { return currencySymbol; }
    public static int decimalPlaces() { return decimalPlaces; }
    public static String errorCode() { return errorCode; }
    public static HistoryStatus historyStatus() { return historyStatus; }
    public static List<EconomyMessage.TransactionEntry> history() { return history; }
    public static int historyPage() { return historyPage; }
    public static boolean historyHasNext() { return historyHasNext; }
    public static PlayersStatus playersStatus() { return playersStatus; }
    public static List<EconomyMessage.PlayerEntry> onlinePlayers() { return onlinePlayers; }
    public static TransferStatus transferStatus() { return transferStatus; }
    public static String transferCode() { return transferCode; }
    public static String transferRecipient() { return transferRecipient; }
    public static String transferAmount() { return transferAmount; }
    public static BankStatus bankStatus() { return bankStatus; }
    public static BigDecimal bankBalance() { return bankBalance; }
    public static BankOperationStatus bankOperationStatus() { return bankOperationStatus; }
    public static String bankOperationCode() { return bankOperationCode; }
    public static String bankOperationAmount() { return bankOperationAmount; }
    public enum RestrictedOffersStatus { IDLE, LOADING, READY, ERROR }
    public enum MetroStatus { IDLE, LOADING, READY, ERROR }
    public enum ContractsStatus { IDLE, LOADING, READY, ERROR }
    public enum BankStatus { IDLE, LOADING, READY, ERROR }
    public enum BankOperationStatus { IDLE, PENDING, SUCCESS, ERROR }
    public enum Status { IDLE, LOADING, READY, ERROR }
    public enum HistoryStatus { IDLE, LOADING, READY, ERROR }
    public enum PlayersStatus { IDLE, LOADING, READY, ERROR }
    public enum TransferStatus { IDLE, PENDING, SUCCESS, ERROR }
}
