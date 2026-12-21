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
