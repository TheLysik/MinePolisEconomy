package ru.minepolis.economy;

import org.bukkit.configuration.file.FileConfiguration;

import java.math.BigDecimal;

import static java.util.Objects.requireNonNull;

/**
 * Immutable, validated settings used by the server economy.
 */
public record EconomySettings(
        String currencyName,
        String currencySymbol,
        BigDecimal startingBalance,
        int decimalPlaces
) {
    private static final String DEFAULT_CURRENCY_NAME = "MinePolis Coin";
    private static final String DEFAULT_CURRENCY_SYMBOL = "$";
    private static final BigDecimal DEFAULT_STARTING_BALANCE = new BigDecimal("100.00");
    private static final int DEFAULT_DECIMAL_PLACES = 2;

    public static EconomySettings load(MinePolisEconomy plugin) {
        FileConfiguration config = plugin.getConfig();

        String currencyName = config.getString("currency.name", DEFAULT_CURRENCY_NAME);
        String currencySymbol = config.getString("currency.symbol", DEFAULT_CURRENCY_SYMBOL);
        Object configuredBalance = config.get("economy.starting-balance",
                DEFAULT_STARTING_BALANCE);
        int decimalPlaces = config.getInt("economy.decimal-places", DEFAULT_DECIMAL_PLACES);

        if (currencyName == null || currencyName.isBlank()) {
            throw new IllegalArgumentException("'currency.name' must not be empty.");
        }
        if (currencySymbol == null || currencySymbol.isBlank()) {
            throw new IllegalArgumentException("'currency.symbol' must not be empty.");
        }
        if (decimalPlaces < 0 || decimalPlaces > 4) {
            throw new IllegalArgumentException("'economy.decimal-places' must be between 0 and 4.");
        }

        BigDecimal startingBalance;
        try {
            startingBalance = new BigDecimal(requireNonNull(configuredBalance,
                    "'economy.starting-balance' must not be null.").toString());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    "'economy.starting-balance' must be a valid decimal number.", exception);
        }

        if (startingBalance.signum() < 0) {
            throw new IllegalArgumentException("'economy.starting-balance' must not be negative.");
        }
        if (startingBalance.stripTrailingZeros().scale() > decimalPlaces) {
            throw new IllegalArgumentException(
                    "'economy.starting-balance' has more decimal places than 'economy.decimal-places'."
            );
        }

        return new EconomySettings(
                currencyName.trim(),
                currencySymbol.trim(),
                startingBalance,
                decimalPlaces
        );
    }
}
