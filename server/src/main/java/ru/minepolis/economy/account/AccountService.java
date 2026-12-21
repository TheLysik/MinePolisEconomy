package ru.minepolis.economy.account;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;

/**
 * Validates economy operations before delegating persistence to a repository.
 */
public final class AccountService {

    private static final BigDecimal MAX_ACCOUNT_BALANCE = new BigDecimal("999999999999999.9999");

    private final AccountRepository repository;
    private final BigDecimal startingBalance;
    private final int decimalPlaces;
    private final Consumer<EconomyAccount> balanceUpdateListener;

    public AccountService(AccountRepository repository, BigDecimal startingBalance, int decimalPlaces) {
        this(repository, startingBalance, decimalPlaces, account -> { });
    }

    public AccountService(
            AccountRepository repository,
            BigDecimal startingBalance,
            int decimalPlaces,
            Consumer<EconomyAccount> balanceUpdateListener
    ) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.balanceUpdateListener = Objects.requireNonNull(balanceUpdateListener, "balanceUpdateListener");
        BigDecimal validatedStartingBalance = Objects.requireNonNull(startingBalance, "startingBalance");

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

    public CompletionStage<EconomyAccount> getOrCreateAccount(UUID playerId) {
        return repository.createIfAbsent(Objects.requireNonNull(playerId, "playerId"), startingBalance);
    }

    public CompletionStage<Optional<EconomyAccount>> findAccount(UUID playerId) {
        return repository.findByPlayerId(Objects.requireNonNull(playerId, "playerId"));
    }


    public CompletionStage<BigDecimal> getBankBalance(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        return repository.createIfAbsent(playerId, startingBalance)
                .thenCompose(ignored -> repository.getBankBalance(playerId));
    }

    public CompletionStage<BankOperationResult> depositToBank(UUID playerId, BigDecimal amount) {
        return executeBankOperation(playerId, amount, true);
    }

    public CompletionStage<BankOperationResult> withdrawFromBank(UUID playerId, BigDecimal amount) {
        return executeBankOperation(playerId, amount, false);
    }

    private CompletionStage<BankOperationResult> executeBankOperation(
            UUID playerId, BigDecimal amount, boolean deposit) {
        Objects.requireNonNull(playerId, "playerId");
        if (!isValidAmount(amount) || amount.compareTo(MAX_ACCOUNT_BALANCE) > 0) {
            return CompletableFuture.completedFuture(new BankOperationResult(
                    BankOperationResult.Status.INVALID_AMOUNT, null, null));
        }
        String reason = deposit ? "Пополнение банковского счёта" : "Снятие с банковского счёта";
        return repository.moveFundsToBank(playerId, amount.setScale(decimalPlaces),
                        deposit, playerId, reason)
                .thenApply(result -> {
                    if (result.successful()) notifyBalanceChanged(result.walletAccount());
                    return result;
                });
    }

    public CompletionStage<AccountOperationResult> deposit(UUID playerId, BigDecimal amount) {
        return executeBalanceOperation(playerId, amount, true, null, "Начисление средств");
    }

    public CompletionStage<AccountOperationResult> withdraw(UUID playerId, BigDecimal amount) {
        return executeBalanceOperation(playerId, amount, false, null, "Снятие средств");
    }

    /**
     * Transfers funds between existing player accounts.
     * The repository is responsible for committing both balance changes atomically.
     */
    public CompletionStage<TransferOperationResult> transfer(
            UUID senderId,
            UUID recipientId,
            BigDecimal amount
    ) {
        Objects.requireNonNull(senderId, "senderId");
        Objects.requireNonNull(recipientId, "recipientId");

        if (senderId.equals(recipientId)) {
            return CompletableFuture.completedFuture(new TransferOperationResult(
                    TransferOperationResult.Status.SAME_ACCOUNT, null, null));
        }
        if (!isValidAmount(amount)) {
            return CompletableFuture.completedFuture(new TransferOperationResult(
                    TransferOperationResult.Status.INVALID_AMOUNT, null, null));
        }

        return repository.transfer(senderId, recipientId, amount.setScale(decimalPlaces), senderId, "Перевод игроку")
                .thenApply(result -> {
                    if (result.successful()) {
                        notifyBalanceChanged(result.senderAccount());
                        notifyBalanceChanged(result.recipientAccount());
                    }
                    return result;
                });
    }

    public CompletionStage<AccountOperationResult> deposit(
            UUID playerId, BigDecimal amount, UUID actorId, String reason) {
        return executeBalanceOperation(playerId, amount, true, actorId, reason);
    }

    public CompletionStage<AccountOperationResult> withdraw(
            UUID playerId, BigDecimal amount, UUID actorId, String reason) {
        return executeBalanceOperation(playerId, amount, false, actorId, reason);
    }

    public CompletionStage<java.util.List<EconomyTransaction>> findRecentTransactions(
            UUID playerId, int limit, int offset) {
        Objects.requireNonNull(playerId, "playerId");
        if (limit < 1 || limit > 100 || offset < 0) {
            throw new IllegalArgumentException("Invalid transaction page.");
        }
        return repository.findRecentTransactions(playerId, limit, offset);
    }

    private CompletionStage<AccountOperationResult> executeBalanceOperation(
            UUID playerId, BigDecimal amount, boolean deposit, UUID actorId, String reason) {
        Objects.requireNonNull(playerId, "playerId");

        if (!isValidAmount(amount)) {
            return CompletableFuture.completedFuture(
                    new AccountOperationResult(AccountOperationResult.Status.INVALID_AMOUNT, null)
            );
        }

        BigDecimal normalizedAmount = amount.setScale(decimalPlaces);
        CompletionStage<AccountOperationResult> operation = deposit
                ? repository.deposit(playerId, normalizedAmount, actorId, reason)
                : repository.withdraw(playerId, normalizedAmount, actorId, reason);

        return operation.thenApply(result -> {
            if (result.successful()) {
                notifyBalanceChanged(result.account());
            }
            return result;
        });
    }

    private void notifyBalanceChanged(EconomyAccount account) {
        balanceUpdateListener.accept(account);
    }

    private boolean isValidAmount(BigDecimal amount) {
        return amount != null && amount.signum() > 0 && !hasExcessPrecision(amount, decimalPlaces);
    }

    private static boolean hasExcessPrecision(BigDecimal amount, int decimalPlaces) {
        return amount.stripTrailingZeros().scale() > decimalPlaces;
    }
}
