package ru.minepolis.economy.account;

import java.math.BigDecimal;
import java.util.Objects;

/** Result of an atomic transfer between a player's wallet and bank account. */
public record BankOperationResult(Status status, EconomyAccount walletAccount, BigDecimal bankBalance) {
    public BankOperationResult {
        Objects.requireNonNull(status, "status");
        if (status == Status.SUCCESS && (walletAccount == null || bankBalance == null)) {
            throw new IllegalArgumentException("A successful bank operation must include both balances.");
        }
        if (bankBalance != null && bankBalance.signum() < 0) {
            throw new IllegalArgumentException("Bank balance cannot be negative.");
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
