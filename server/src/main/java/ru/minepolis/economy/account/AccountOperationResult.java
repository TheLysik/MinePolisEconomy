package ru.minepolis.economy.account;

import java.util.Objects;

/**
 * Result of an atomic balance operation.
 *
 * The account is present when the repository can provide the resulting
 * account snapshot (including when a withdrawal is rejected for insufficient
 * funds). It is absent when no account was found or the amount was invalid.
 */
public record AccountOperationResult(
        Status status,
        EconomyAccount account
) {
    public AccountOperationResult {
        Objects.requireNonNull(status, "status");

        if (status == Status.SUCCESS && account == null) {
            throw new IllegalArgumentException("A successful operation must include an account.");
        }
        if (status == Status.ACCOUNT_NOT_FOUND && account != null) {
            throw new IllegalArgumentException("A missing account result cannot include an account.");
        }
    }

    public boolean successful() {
        return status == Status.SUCCESS;
    }

    public enum Status {
        SUCCESS,
        ACCOUNT_NOT_FOUND,
        INVALID_AMOUNT,
        INSUFFICIENT_FUNDS
    }
}
