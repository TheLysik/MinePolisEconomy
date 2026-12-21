package ru.minepolis.economy.account;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import static org.junit.jupiter.api.Assertions.*;

class AccountServiceTest {

    private static final Instant CREATED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-01-02T00:00:00Z");

    @Test
    void createsAccountWithConfiguredStartingBalance() {
        InMemoryAccountRepository repository = new InMemoryAccountRepository();
        AccountService service = new AccountService(repository, new BigDecimal("25.50"), 2);
        UUID playerId = UUID.randomUUID();

        EconomyAccount account = service.getOrCreateAccount(playerId).toCompletableFuture().join();

        assertEquals(playerId, account.playerId());
        assertEquals(new BigDecimal("25.50"), account.balance());
        assertEquals(new BigDecimal("25.50"), repository.lastStartingBalance);
    }

    @Test
    void normalizesStartingBalanceToConfiguredScale() {
        InMemoryAccountRepository repository = new InMemoryAccountRepository();
        AccountService service = new AccountService(repository, new BigDecimal("25.5"), 2);

        EconomyAccount account = service.getOrCreateAccount(UUID.randomUUID())
                .toCompletableFuture().join();

        assertEquals(new BigDecimal("25.50"), account.balance());
    }

    @Test
    void rejectsNegativeStartingBalance() {
        InMemoryAccountRepository repository = new InMemoryAccountRepository();

        assertThrows(IllegalArgumentException.class,
                () -> new AccountService(repository, new BigDecimal("-1.00"), 2));
    }

    @Test
    void rejectsStartingBalanceWithExcessPrecision() {
        InMemoryAccountRepository repository = new InMemoryAccountRepository();

        assertThrows(IllegalArgumentException.class,
                () -> new AccountService(repository, new BigDecimal("1.234"), 2));
    }

    @Test
    void rejectsUnsupportedCurrencyPrecision() {
        InMemoryAccountRepository repository = new InMemoryAccountRepository();

        assertThrows(IllegalArgumentException.class,
                () -> new AccountService(repository, BigDecimal.ZERO, 5));
        assertThrows(IllegalArgumentException.class,
                () -> new AccountService(repository, BigDecimal.ZERO, -1));
    }

    @Test
    void rejectsInvalidAmountsWithoutCallingRepository() {
        InMemoryAccountRepository repository = new InMemoryAccountRepository();
        AccountService service = new AccountService(repository, BigDecimal.ZERO, 2);
        UUID playerId = UUID.randomUUID();

        BigDecimal[] invalidAmounts = {
                null,
                BigDecimal.ZERO,
                new BigDecimal("-0.01"),
                new BigDecimal("1.234")
        };

        for (BigDecimal amount : invalidAmounts) {
            AccountOperationResult deposit = service.deposit(playerId, amount)
                    .toCompletableFuture().join();
            AccountOperationResult withdraw = service.withdraw(playerId, amount)
                    .toCompletableFuture().join();

            assertEquals(AccountOperationResult.Status.INVALID_AMOUNT, deposit.status());
            assertEquals(AccountOperationResult.Status.INVALID_AMOUNT, withdraw.status());
            assertNull(deposit.account());
            assertNull(withdraw.account());
        }

        assertEquals(0, repository.depositCalls);
        assertEquals(0, repository.withdrawCalls);
    }

    @Test
    void allowsTrailingZerosAndNormalizesAmount() {
        InMemoryAccountRepository repository = new InMemoryAccountRepository();
        UUID playerId = UUID.randomUUID();
        repository.seed(playerId, new BigDecimal("5.00"));
        AccountService service = new AccountService(repository, BigDecimal.ZERO, 2);

        AccountOperationResult result = service.deposit(playerId, new BigDecimal("1.2300"))
                .toCompletableFuture().join();

        assertEquals(AccountOperationResult.Status.SUCCESS, result.status());
        assertEquals(new BigDecimal("1.23"), repository.lastDepositAmount);
        assertEquals(new BigDecimal("6.23"), result.account().balance());
    }

    @Test
    void depositsAndWithdrawsFunds() {
        InMemoryAccountRepository repository = new InMemoryAccountRepository();
        UUID playerId = UUID.randomUUID();
        repository.seed(playerId, new BigDecimal("10.00"));
        AccountService service = new AccountService(repository, BigDecimal.ZERO, 2);

        AccountOperationResult deposit = service.deposit(playerId, new BigDecimal("2.50"))
                .toCompletableFuture().join();
        AccountOperationResult withdraw = service.withdraw(playerId, new BigDecimal("1.25"))
                .toCompletableFuture().join();

        assertEquals(AccountOperationResult.Status.SUCCESS, deposit.status());
        assertEquals(new BigDecimal("12.50"), deposit.account().balance());
        assertEquals(AccountOperationResult.Status.SUCCESS, withdraw.status());
        assertEquals(new BigDecimal("11.25"), withdraw.account().balance());
        assertEquals(1, repository.depositCalls);
        assertEquals(1, repository.withdrawCalls);
    }

    @Test
    void returnsInsufficientFundsWhenWithdrawalExceedsBalance() {
        InMemoryAccountRepository repository = new InMemoryAccountRepository();
        UUID playerId = UUID.randomUUID();
        repository.seed(playerId, new BigDecimal("3.00"));
        AccountService service = new AccountService(repository, BigDecimal.ZERO, 2);

        AccountOperationResult result = service.withdraw(playerId, new BigDecimal("4.00"))
                .toCompletableFuture().join();

        assertEquals(AccountOperationResult.Status.INSUFFICIENT_FUNDS, result.status());
        assertEquals(new BigDecimal("3.00"), result.account().balance());
    }

    @Test
    void findsExistingAccountWithoutCreatingOne() {
        InMemoryAccountRepository repository = new InMemoryAccountRepository();
        UUID playerId = UUID.randomUUID();
        repository.seed(playerId, new BigDecimal("7.00"));
        AccountService service = new AccountService(repository, new BigDecimal("100.00"), 2);

        Optional<EconomyAccount> found = service.findAccount(playerId).toCompletableFuture().join();
        Optional<EconomyAccount> missing = service.findAccount(UUID.randomUUID()).toCompletableFuture().join();

        assertTrue(found.isPresent());
        assertEquals(new BigDecimal("7.00"), found.orElseThrow().balance());
        assertTrue(missing.isEmpty());
        assertEquals(1, repository.accounts.size());
    }

    private static final class InMemoryAccountRepository implements AccountRepository {
        private final Map<UUID, EconomyAccount> accounts = new HashMap<>();
        private int depositCalls;
        private int withdrawCalls;
        private BigDecimal lastStartingBalance;
        private BigDecimal lastDepositAmount;

        void seed(UUID playerId, BigDecimal balance) {
            accounts.put(playerId, new EconomyAccount(playerId, balance, CREATED_AT, CREATED_AT));
        }

        @Override
        public CompletionStage<Optional<EconomyAccount>> findByPlayerId(UUID playerId) {
            return CompletableFuture.completedFuture(Optional.ofNullable(accounts.get(playerId)));
        }

        @Override
        public CompletionStage<EconomyAccount> createIfAbsent(UUID playerId, BigDecimal startingBalance) {
            lastStartingBalance = startingBalance;
            return CompletableFuture.completedFuture(
                    accounts.computeIfAbsent(playerId,
                            id -> new EconomyAccount(id, startingBalance, CREATED_AT, CREATED_AT))
            );
        }

        @Override
        public CompletionStage<AccountOperationResult> deposit(UUID playerId, BigDecimal amount) {
            depositCalls++;
            lastDepositAmount = amount;
            EconomyAccount account = accounts.get(playerId);
            if (account == null) {
                return CompletableFuture.completedFuture(new AccountOperationResult(
                        AccountOperationResult.Status.ACCOUNT_NOT_FOUND, null));
            }

            EconomyAccount updated = account.withBalance(account.balance().add(amount), UPDATED_AT);
            accounts.put(playerId, updated);
            return CompletableFuture.completedFuture(new AccountOperationResult(
                    AccountOperationResult.Status.SUCCESS, updated));
        }

        @Override
        public CompletionStage<AccountOperationResult> withdraw(UUID playerId, BigDecimal amount) {
            withdrawCalls++;
            EconomyAccount account = accounts.get(playerId);
            if (account == null) {
                return CompletableFuture.completedFuture(new AccountOperationResult(
                        AccountOperationResult.Status.ACCOUNT_NOT_FOUND, null));
            }
            if (account.balance().compareTo(amount) < 0) {
                return CompletableFuture.completedFuture(new AccountOperationResult(
                        AccountOperationResult.Status.INSUFFICIENT_FUNDS, account));
            }

            EconomyAccount updated = account.withBalance(account.balance().subtract(amount), UPDATED_AT);
            accounts.put(playerId, updated);
            return CompletableFuture.completedFuture(new AccountOperationResult(
                    AccountOperationResult.Status.SUCCESS, updated));
        }
    }
}
