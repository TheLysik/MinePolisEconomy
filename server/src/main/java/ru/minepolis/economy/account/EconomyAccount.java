package ru.minepolis.economy.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable snapshot of a player's economy account.
 *
 * Monetary values use BigDecimal; floating-point types must never be used
 * for account balances.
 */
public record EconomyAccount(
        UUID playerId,
        BigDecimal balance,
        Instant createdAt,
        Instant updatedAt
) {
    public EconomyAccount {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(balance, "balance");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(updatedAt, "updatedAt");

        if (balance.signum() < 0) {
            throw new IllegalArgumentException("Account balance cannot be negative.");
        }
        if (updatedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("updatedAt cannot be before createdAt.");
        }
    }

    /**
     * Creates a new immutable account snapshot with the supplied balance.
     */
    public EconomyAccount withBalance(BigDecimal newBalance, Instant changedAt) {
        return new EconomyAccount(playerId, newBalance, createdAt, changedAt);
    }
}
