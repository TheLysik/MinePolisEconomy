package ru.minepolis.economy.account;

import java.util.Objects;

/**
 * Result of an atomic player-to-player transfer.
 * Account snapshots are included when the corresponding accounts exist.
 */
public record TransferOperationResult(
        Status status,
        EconomyAccount senderAccount,
        EconomyAccount recipientAccount
) {
    public TransferOperationResult {
        Objects.requireNonNull(status, "status");
        if (status == Status.SUCCESS && (senderAccount == null || recipientAccount == null)) {
            throw new IllegalArgumentException("A successful transfer must include both account snapshots.");
        }
    }

    public boolean successful() {
        return status == Status.SUCCESS;
    }

    public enum Status {
        SUCCESS,
        INVALID_AMOUNT,
        SAME_ACCOUNT,
        SENDER_NOT_FOUND,
        RECIPIENT_NOT_FOUND,
        INSUFFICIENT_FUNDS
    }
}
