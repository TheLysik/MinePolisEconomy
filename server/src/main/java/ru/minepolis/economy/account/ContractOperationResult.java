package ru.minepolis.economy.account;

import java.util.Objects;

/** Result of a state-changing contract operation. */
public record ContractOperationResult(Status status, EconomyContract contract, EconomyAccount affectedAccount) {
    public ContractOperationResult { Objects.requireNonNull(status, "status"); }
    public boolean successful() { return status == Status.SUCCESS; }
    public enum Status {
        SUCCESS, INVALID_AMOUNT, INSUFFICIENT_FUNDS, NOT_FOUND, NOT_OWNER,
        NOT_WORKER, INVALID_STATUS, SELF_ACCEPT, BALANCE_LIMIT
    }
}
