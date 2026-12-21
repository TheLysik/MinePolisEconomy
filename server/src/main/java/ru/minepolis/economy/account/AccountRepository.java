package ru.minepolis.economy.account;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletionStage;

/**
 * Persistence contract for player economy accounts.
 *
 * Implementations must guarantee that player IDs are unique and that
 * deposit/withdraw operations are atomic. In particular, concurrent
 * withdrawals must never spend the same funds twice or produce a negative
 * balance. Implementations backed by a database should enforce this guarantee
 * in the database transaction, not only with in-process synchronization.
 *
 * All methods are asynchronous so a database implementation never needs to
 * block the Minecraft server thread. Exceptional completion represents an
 * infrastructure/persistence failure; expected business rejections are
 * returned as AccountOperationResult statuses.
 */
public interface AccountRepository {

    /**
     * Finds an account without creating one.
     */
    CompletionStage<Optional<EconomyAccount>> findByPlayerId(UUID playerId);

    /**
     * Creates an account with the starting balance only when one does not
     * already exist. The uniqueness check and insert must be atomic.
     *
     * @return the existing account or the newly created account
     */
    CompletionStage<EconomyAccount> createIfAbsent(UUID playerId, BigDecimal startingBalance);

    /**
     * Atomically adds a strictly positive amount to an existing account.
     * Amount scale/decimal-place validation belongs to the economy service,
     * which has access to the configured currency precision.
     */
    CompletionStage<AccountOperationResult> deposit(UUID playerId, BigDecimal amount);

    /**
     * Atomically subtracts a strictly positive amount from an existing
     * account. If the balance is insufficient, no change may be made.
     */
    CompletionStage<AccountOperationResult> withdraw(UUID playerId, BigDecimal amount);
}
