package ru.minepolis.client.network;

import java.math.BigDecimal;

/**
 * Client-side presentation state. It is never authoritative for transactions.
 */
public final class EconomyClientState {

    private static Status status = Status.IDLE;
    private static BigDecimal balance;
    private static String currencyName = "Арконы";
    private static String currencySymbol = "✦";
    private static int decimalPlaces = 2;
    private static String errorCode;

    private EconomyClientState() {
    }

    public static void setLoading() {
        status = Status.LOADING;
        balance = null;
        errorCode = null;
    }

    public static void setBalance(
            BigDecimal newBalance,
            String newCurrencyName,
            String newCurrencySymbol,
            int newDecimalPlaces
    ) {
        balance = newBalance;
        currencyName = newCurrencyName;
        currencySymbol = newCurrencySymbol;
        decimalPlaces = newDecimalPlaces;
        errorCode = null;
        status = Status.READY;
    }

    public static void setError(String code) {
        balance = null;
        errorCode = code;
        status = Status.ERROR;
    }

    public static void reset() {
        balance = null;
        errorCode = null;
        status = Status.IDLE;
    }

    public static Status status() {
        return status;
    }

    public static BigDecimal balance() {
        return balance;
    }

    public static String currencyName() {
        return currencyName;
    }

    public static String currencySymbol() {
        return currencySymbol;
    }

    public static int decimalPlaces() {
        return decimalPlaces;
    }

    public static String errorCode() {
        return errorCode;
    }

    public enum Status {
        IDLE,
        LOADING,
        READY,
        ERROR
    }
}
