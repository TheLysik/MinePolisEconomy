package ru.minepolis.client.network;

import ru.minepolis.common.EconomyMessage;

import java.math.BigDecimal;
import java.util.List;

/** Client presentation state; the server remains authoritative. */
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
    public static void reset() {
        balance = null; errorCode = null; status = Status.IDLE;
        history = List.of(); historyPage = 0; historyHasNext = false; historyStatus = HistoryStatus.IDLE;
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
    public enum Status { IDLE, LOADING, READY, ERROR }
    public enum HistoryStatus { IDLE, LOADING, READY, ERROR }
}
