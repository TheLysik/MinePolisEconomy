package ru.minepolis.economy.account;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

/**
 * Validates economy operations before delegating persistence to a repository.
 *
 * This class contains business-level amount validation. Atomicity and
 * concurrency safety remain the responsibility of the repository
 * implementation.
 */
public final class AccountService {

    private final AccountRepository repository;
    private final BigDecimal startingBalance;
    private final int decimalPlaces;

    public AccountService(
            AccountRepository repository,
            BigDecimal startingBalance,
            int decimalPlaces
    ) {
        this.repository = Objects.requireNonNull(repository, "repository");
        BigDecimal validatedStartingBalance =
                Objects.requireNonNull(startingBalance, "startingBalance");

        if (validatedStartingBalance.signum() < 0) {
            throw new IllegalArgumentException("Starting balance cannot be negative.");
        }
        if (decimalPlaces < 0 || decimalPlaces > 4) {
            throw new IllegalArgumentException("decimalPlaces must be between 0 and 4.");
        }
        if (hasExcessPrecision(validatedStartingBalance, decimalPlaces)) {
            throw new IllegalArgumentException(
                    "Starting balance has more decimal places than the currency allows."
            );
        }

        this.decimalPlaces = decimalPlaces;
        this.startingBalance = validatedStartingBalance.setScale(decimalPlaces);
    }

    /**
     * Returns an existing account or creates it with the configured
     * starting balance. The repository guarantees this operation is unique.
     */
    public CompletionStage<EconomyAccount> getOrCreateAccount(UUID playerId) {
        return repository.createIfAbsent(
                Objects.requireNonNull(playerId, "playerId"),
                startingBalance
        );
    }

    /**
     * Finds an account without creating one.
     */
    public CompletionStage<Optional<EconomyAccount>> findAccount(UUID playerId) {
        return repository.findByPlayerId(Objects.requireNonNull(playerId, "playerId"));
    }

    /**
     * Deposits a positive amount with the configured currency precision.
     */
    public CompletionStage<AccountOperationResult> deposit(UUID playerId, BigDecimal amount) {
        return executeBalanceOperation(playerId, amount, true);
    }

    /**
     * Withdraws a positive amount with the configured currency precision.
     */
    public CompletionStage<AccountOperationResult> withdraw(UUID playerId, BigDecimal amount) {
        return executeBalanceOperation(playerId, amount, false);
    }

    private CompletionStage<AccountOperationResult> executeBalanceOperation(
            UUID playerId,
            BigDecimal amount,
            boolean deposit
    ) {
        Objects.requireNonNull(playerId, "playerId");

        if (!isValidAmount(amount)) {
            return CompletableFuture.completedFuture(
                    new AccountOperationResult(AccountOperationResult.Status.INVALID_AMOUNT, null)
            );
        }

        BigDecimal normalizedAmount = amount.setScale(decimalPlaces);
        return deposit
                ? repository.deposit(playerId, normalizedAmount)
                : repository.withdraw(playerId, normalizedAmount);
    }

    private boolean isValidAmount(BigDecimal amount) {
        return amount != null
                && amount.signum() > 0
                && !hasExcessPrecision(amount, decimalPlaces);
    }

    private static boolean hasExcessPrecision(BigDecimal amount, int decimalPlaces) {
        return amount.stripTrailingZeros().scale() > decimalPlaces;
    }
}
