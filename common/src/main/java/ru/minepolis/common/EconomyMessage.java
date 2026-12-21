package ru.minepolis.common;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Messages exchanged between the Paper plugin and the NeoForge client.
 * Client messages are requests only; monetary values are always server-owned.
 */
public sealed interface EconomyMessage permits
        EconomyMessage.RequestBalance,
        EconomyMessage.BalanceResponse,
        EconomyMessage.ErrorResponse {

    record RequestBalance() implements EconomyMessage {
    }

    record BalanceResponse(
            BigDecimal balance,
            String currencyName,
            String currencySymbol,
            int decimalPlaces
    ) implements EconomyMessage {
        public BalanceResponse {
            Objects.requireNonNull(balance, "balance");
            Objects.requireNonNull(currencyName, "currencyName");
            Objects.requireNonNull(currencySymbol, "currencySymbol");

            if (balance.signum() < 0) {
                throw new IllegalArgumentException("Balance cannot be negative.");
            }
            if (currencyName.isBlank() || currencyName.length() > 48) {
                throw new IllegalArgumentException("Invalid currency name.");
            }
            if (currencySymbol.isBlank() || currencySymbol.length() > 12) {
                throw new IllegalArgumentException("Invalid currency symbol.");
            }
            if (decimalPlaces < 0 || decimalPlaces > 4) {
                throw new IllegalArgumentException("decimalPlaces must be between 0 and 4.");
            }
            if (balance.stripTrailingZeros().scale() > decimalPlaces) {
                throw new IllegalArgumentException("Balance exceeds configured currency precision.");
            }
        }
    }

    record ErrorResponse(String code) implements EconomyMessage {
        public ErrorResponse {
            Objects.requireNonNull(code, "code");
            if (code.isBlank() || code.length() > 64) {
                throw new IllegalArgumentException("Invalid error code.");
            }
        }
    }
}
