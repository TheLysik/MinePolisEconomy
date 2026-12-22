package ru.minepolis.economy.account;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletionStage;

/**
 * Persistence contract for player economy accounts.
 *
 * Implementations must guarantee that player IDs are unique and that
 * balance mutations are atomic. Concurrent withdrawals must never spend
 * the same funds twice or produce a negative balance.
 */
public interface AccountRepository {

    CompletionStage<Optional<EconomyAccount>> findByPlayerId(UUID playerId);

    CompletionStage<EconomyAccount> createIfAbsent(UUID playerId, BigDecimal startingBalance);

    CompletionStage<AccountOperationResult> deposit(UUID playerId, BigDecimal amount);

    CompletionStage<AccountOperationResult> withdraw(UUID playerId, BigDecimal amount);

    /** Returns the player's separate bank balance, creating an empty account if needed. */
    default CompletionStage<BigDecimal> getBankBalance(UUID playerId) {
        return java.util.concurrent.CompletableFuture.failedFuture(
                new UnsupportedOperationException("Bank accounts are not supported by this repository."));
    }

    /** Atomically moves funds between the wallet and the player's bank account. */
    default CompletionStage<BankOperationResult> moveFundsToBank(
            UUID playerId, BigDecimal amount, boolean deposit, UUID actorId, String reason) {
        return java.util.concurrent.CompletableFuture.failedFuture(
                new UnsupportedOperationException("Bank operations are not supported by this repository."));
    }

    default CompletionStage<AccountOperationResult> deposit(
            UUID playerId, BigDecimal amount, UUID actorId, String reason) {
        return deposit(playerId, amount);
    }

    default CompletionStage<AccountOperationResult> withdraw(
            UUID playerId, BigDecimal amount, UUID actorId, String reason) {
        return withdraw(playerId, amount);
    }

    default CompletionStage<java.util.List<EconomyTransaction>> findRecentTransactions(
            UUID playerId, int limit, int offset) {
        return java.util.concurrent.CompletableFuture.completedFuture(java.util.List.of());
    }

    /**
     * Moves funds between two existing accounts as one indivisible operation.
     * Implementations must never leave only one side of the transfer applied.
     */

    default CompletionStage<ContractOperationResult> createContract(UUID creatorId, String title, String description, BigDecimal reward) {
        return java.util.concurrent.CompletableFuture.failedFuture(new UnsupportedOperationException("Contracts are not supported."));
    }
    default CompletionStage<java.util.List<EconomyContract>> findContracts(UUID playerId, int filter, int limit) {
        return java.util.concurrent.CompletableFuture.completedFuture(java.util.List.of());
    }
    default CompletionStage<ContractOperationResult> acceptContract(UUID contractId, UUID workerId) {
        return java.util.concurrent.CompletableFuture.failedFuture(new UnsupportedOperationException("Contracts are not supported."));
    }
    default CompletionStage<ContractOperationResult> submitContract(UUID contractId, UUID workerId) {
        return java.util.concurrent.CompletableFuture.failedFuture(new UnsupportedOperationException("Contracts are not supported."));
    }
    default CompletionStage<ContractOperationResult> completeContract(UUID contractId, UUID creatorId) {
        return java.util.concurrent.CompletableFuture.failedFuture(new UnsupportedOperationException("Contracts are not supported."));
    }
    default CompletionStage<ContractOperationResult> cancelContract(UUID contractId, UUID creatorId) {
        return java.util.concurrent.CompletableFuture.failedFuture(new UnsupportedOperationException("Contracts are not supported."));
    }

    CompletionStage<TransferOperationResult> transfer(
            UUID senderId,
            UUID recipientId,
            BigDecimal amount
    );

    default CompletionStage<TransferOperationResult> transfer(
            UUID senderId, UUID recipientId, BigDecimal amount, UUID actorId, String reason) {
        return transfer(senderId, recipientId, amount);
    }
}
