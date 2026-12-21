package ru.minepolis.client.network;

import ru.minepolis.common.EconomyMessage;

import java.math.BigDecimal;
import java.util.List;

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

    private EconomyClientState() { }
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
    public static void resetTransfer() {
        transferStatus = TransferStatus.IDLE; transferCode = null;
        transferRecipient = null; transferAmount = null;
    }
    public static void reset() {
        balance = null; errorCode = null; status = Status.IDLE;
        history = List.of(); historyPage = 0; historyHasNext = false; historyStatus = HistoryStatus.IDLE;
        onlinePlayers = List.of(); playersStatus = PlayersStatus.IDLE; resetTransfer();
    }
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
    public enum Status { IDLE, LOADING, READY, ERROR }
    public enum HistoryStatus { IDLE, LOADING, READY, ERROR }
    public enum PlayersStatus { IDLE, LOADING, READY, ERROR }
    public enum TransferStatus { IDLE, PENDING, SUCCESS, ERROR }
}
