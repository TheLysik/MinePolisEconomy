package ru.minepolis.common;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Formats the Russian display form of the MinePolis currency.
 */
public final class CurrencyFormatter {

    private CurrencyFormatter() {
    }

    /**
     * Returns the display form for the configured currency name.
     * The MinePolis currency is configured in plural form: "Арконы".
     */
    public static String formatName(BigDecimal amount, String currencyName) {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currencyName, "currencyName");

        if (!currencyName.equalsIgnoreCase("Арконы")) {
            return currencyName;
        }

        if (amount.stripTrailingZeros().scale() > 0) {
            return "Аркона";
        }

        int lastTwoDigits = amount.abs().remainder(BigDecimal.valueOf(100)).intValue();
        if (lastTwoDigits >= 11 && lastTwoDigits <= 14) {
            return "Аркон";
        }

        int lastDigit = lastTwoDigits % 10;
        return lastDigit >= 2 && lastDigit <= 4 ? "Аркона" : "Аркон";
    }
}
