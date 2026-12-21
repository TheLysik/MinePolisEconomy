package ru.minepolis.economy.account;

import com.zaxxer.hikari.HikariDataSource;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;

/** MySQL-backed account repository. All JDBC work runs on the database executor. */
public final class MySqlAccountRepository implements AccountRepository, AutoCloseable {

    private static final String TABLE_NAME = "minepolis_accounts";

    private final DataSource dataSource;
    private final Executor databaseExecutor;
    private final HikariDataSource ownedDataSource;

    public MySqlAccountRepository(DataSource dataSource, Executor databaseExecutor) {
        this(dataSource, databaseExecutor, null);
    }

    public MySqlAccountRepository(HikariDataSource dataSource, Executor databaseExecutor, boolean ownsDataSource) {
        this(dataSource, databaseExecutor, ownsDataSource ? dataSource : null);
    }

    private MySqlAccountRepository(DataSource dataSource, Executor databaseExecutor,
                                   HikariDataSource ownedDataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.databaseExecutor = Objects.requireNonNull(databaseExecutor, "databaseExecutor");
        this.ownedDataSource = ownedDataSource;
    }

    /** Creates the account table if it does not already exist. */
    public CompletionStage<Void> initializeSchema() {
        return CompletableFuture.runAsync(() -> {
            String sql = """
                    CREATE TABLE IF NOT EXISTS %s (
                        player_uuid CHAR(36) NOT NULL,
                        balance DECIMAL(19, 4) NOT NULL DEFAULT 0.0000,
                        created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                            ON UPDATE CURRENT_TIMESTAMP,
                        PRIMARY KEY (player_uuid),
                        CONSTRAINT chk_minepolis_balance_non_negative CHECK (balance >= 0)
                    ) ENGINE=InnoDB
                    """.formatted(TABLE_NAME);

            String transactionsSql = """
                    CREATE TABLE IF NOT EXISTS minepolis_transactions (
                        id CHAR(36) NOT NULL,
                        operation_id CHAR(36) NOT NULL,
                        player_uuid CHAR(36) NOT NULL,
                        counterparty_uuid CHAR(36) NULL,
                        actor_uuid CHAR(36) NULL,
                        type VARCHAR(32) NOT NULL,
                        amount DECIMAL(19, 4) NOT NULL,
                        balance_before DECIMAL(19, 4) NOT NULL,
                        balance_after DECIMAL(19, 4) NOT NULL,
                        reason VARCHAR(255) NOT NULL,
                        created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        PRIMARY KEY (id),
                        INDEX idx_minepolis_transactions_player_time (player_uuid, created_at, id),
                        INDEX idx_minepolis_transactions_operation (operation_id),
                        CONSTRAINT chk_minepolis_transaction_amount CHECK (amount > 0)
                    ) ENGINE=InnoDB
                    """;
            try (Connection connection = dataSource.getConnection();
                 Statement statement = connection.createStatement()) {
                statement.execute(sql);
                statement.execute(transactionsSql);
            } catch (SQLException exception) {
                throw new AccountPersistenceException("Could not initialize the accounts table.", exception);
            }
        }, databaseExecutor);
    }

    @Override
    public CompletionStage<Optional<EconomyAccount>> findByPlayerId(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        return CompletableFuture.supplyAsync(() -> {
            String sql = "SELECT player_uuid, balance, created_at, updated_at FROM "
                    + TABLE_NAME + " WHERE player_uuid = ?";
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, playerId.toString());
                try (ResultSet resultSet = statement.executeQuery()) {
                    return resultSet.next() ? Optional.of(mapAccount(resultSet)) : Optional.empty();
                }
            } catch (SQLException exception) {
                throw new AccountPersistenceException("Could not load account " + playerId + ".", exception);
            }
        }, databaseExecutor);
    }

    @Override
    public CompletionStage<EconomyAccount> createIfAbsent(UUID playerId, BigDecimal startingBalance) {
        Objects.requireNonNull(playerId, "playerId");
        requireNonNegative(startingBalance, "startingBalance");
        return CompletableFuture.supplyAsync(() -> {
            String insertSql = """
                    INSERT INTO %s (player_uuid, balance)
                    VALUES (?, ?)
                    ON DUPLICATE KEY UPDATE player_uuid = VALUES(player_uuid)
                    """.formatted(TABLE_NAME);
            String selectSql = "SELECT player_uuid, balance, created_at, updated_at FROM "
                    + TABLE_NAME + " WHERE player_uuid = ?";
            try (Connection connection = dataSource.getConnection()) {
                try (PreparedStatement insert = connection.prepareStatement(insertSql)) {
                    insert.setString(1, playerId.toString());
                    insert.setBigDecimal(2, startingBalance);
                    insert.executeUpdate();
                }
                try (PreparedStatement select = connection.prepareStatement(selectSql)) {
                    select.setString(1, playerId.toString());
                    try (ResultSet resultSet = select.executeQuery()) {
                        if (!resultSet.next()) {
                            throw new SQLException("Account was not available after insert.");
                        }
                        return mapAccount(resultSet);
                    }
                }
            } catch (SQLException exception) {
                throw new AccountPersistenceException("Could not create or load account " + playerId + ".", exception);
            }
        }, databaseExecutor);
    }

    @Override
    public CompletionStage<AccountOperationResult> deposit(UUID playerId, BigDecimal amount) {
        return deposit(playerId, amount, null, "Начисление средств");
    }

    @Override
    public CompletionStage<AccountOperationResult> deposit(UUID playerId, BigDecimal amount, UUID actorId, String reason) {
        return updateBalance(playerId, amount, true, actorId, reason);
    }

    @Override
    public CompletionStage<AccountOperationResult> withdraw(UUID playerId, BigDecimal amount) {
        return withdraw(playerId, amount, null, "Снятие средств");
    }

    @Override
    public CompletionStage<AccountOperationResult> withdraw(UUID playerId, BigDecimal amount, UUID actorId, String reason) {
        return updateBalance(playerId, amount, false, actorId, reason);
    }

    @Override
    public CompletionStage<TransferOperationResult> transfer(UUID senderId, UUID recipientId, BigDecimal amount) {
        return transfer(senderId, recipientId, amount, senderId, "Перевод игроку");
    }

    @Override
    public CompletionStage<TransferOperationResult> transfer(
            UUID senderId, UUID recipientId, BigDecimal amount, UUID actorId, String reason) {
        Objects.requireNonNull(senderId, "senderId");
        Objects.requireNonNull(recipientId, "recipientId");
        requirePositive(amount, "amount");

        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    // Lock in a deterministic order to reduce deadlocks when two players
                    // attempt to transfer to each other at the same time.
                    UUID firstId = senderId.toString().compareTo(recipientId.toString()) < 0
                            ? senderId : recipientId;
                    UUID secondId = firstId.equals(senderId) ? recipientId : senderId;

                    EconomyAccount first = lockAccount(connection, firstId);
                    EconomyAccount second = lockAccount(connection, secondId);
                    EconomyAccount sender = senderId.equals(firstId) ? first : second;
                    EconomyAccount recipient = recipientId.equals(firstId) ? first : second;

                    if (sender == null) {
                        connection.rollback();
                        return new TransferOperationResult(
                                TransferOperationResult.Status.SENDER_NOT_FOUND, null, recipient);
                    }
                    if (recipient == null) {
                        connection.rollback();
                        return new TransferOperationResult(
                                TransferOperationResult.Status.RECIPIENT_NOT_FOUND, sender, null);
                    }
                    if (sender.balance().compareTo(amount) < 0) {
                        connection.rollback();
                        return new TransferOperationResult(
                                TransferOperationResult.Status.INSUFFICIENT_FUNDS, sender, recipient);
                    }

                    String debitSql = "UPDATE " + TABLE_NAME
                            + " SET balance = balance - ? WHERE player_uuid = ? AND balance >= ?";
                    String creditSql = "UPDATE " + TABLE_NAME
                            + " SET balance = balance + ? WHERE player_uuid = ?";

                    try (PreparedStatement debit = connection.prepareStatement(debitSql);
                         PreparedStatement credit = connection.prepareStatement(creditSql)) {
                        debit.setBigDecimal(1, amount);
                        debit.setString(2, senderId.toString());
                        debit.setBigDecimal(3, amount);
                        if (debit.executeUpdate() != 1) {
                            throw new SQLException("Sender balance changed during a locked transfer.");
                        }

                        credit.setBigDecimal(1, amount);
                        credit.setString(2, recipientId.toString());
                        if (credit.executeUpdate() != 1) {
                            throw new SQLException("Recipient account disappeared during a locked transfer.");
                        }
                    }

                    EconomyAccount updatedSender = selectAccount(connection, senderId);
                    EconomyAccount updatedRecipient = selectAccount(connection, recipientId);
                    UUID operationId = UUID.randomUUID();
                    insertTransaction(connection, operationId, senderId, recipientId, actorId,
                            "TRANSFER_SENT", amount, sender.balance(), updatedSender.balance(), reason);
                    insertTransaction(connection, operationId, recipientId, senderId, actorId,
                            "TRANSFER_RECEIVED", amount, recipient.balance(), updatedRecipient.balance(), reason);
                    connection.commit();
                    return new TransferOperationResult(
                            TransferOperationResult.Status.SUCCESS, updatedSender, updatedRecipient);
                } catch (SQLException | RuntimeException exception) {
                    try {
                        connection.rollback();
                    } catch (SQLException rollbackException) {
                        exception.addSuppressed(rollbackException);
                    }
                    throw exception;
                }
            } catch (SQLException exception) {
                throw new AccountPersistenceException(
                        "Could not transfer funds from " + senderId + " to " + recipientId + ".", exception);
            }
        }, databaseExecutor);
    }

    private CompletionStage<AccountOperationResult> updateBalance(
            UUID playerId, BigDecimal amount, boolean deposit) {
        Objects.requireNonNull(playerId, "playerId");
        requirePositive(amount, "amount");

        return CompletableFuture.supplyAsync(() -> {
            String updateSql = deposit
                    ? "UPDATE " + TABLE_NAME + " SET balance = balance + ? WHERE player_uuid = ?"
                    : "UPDATE " + TABLE_NAME
                        + " SET balance = balance - ? WHERE player_uuid = ? AND balance >= ?";
            String selectSql = "SELECT player_uuid, balance, created_at, updated_at FROM "
                    + TABLE_NAME + " WHERE player_uuid = ?";

            try (Connection connection = dataSource.getConnection()) {
                int updatedRows;
                try (PreparedStatement update = connection.prepareStatement(updateSql)) {
                    update.setBigDecimal(1, amount);
                    update.setString(2, playerId.toString());
                    if (!deposit) {
                        update.setBigDecimal(3, amount);
                    }
                    updatedRows = update.executeUpdate();
                }
                try (PreparedStatement select = connection.prepareStatement(selectSql)) {
                    select.setString(1, playerId.toString());
                    try (ResultSet resultSet = select.executeQuery()) {
                        if (!resultSet.next()) {
                            return new AccountOperationResult(
                                    AccountOperationResult.Status.ACCOUNT_NOT_FOUND, null);
                        }
                        EconomyAccount account = mapAccount(resultSet);
                        if (updatedRows == 0 && !deposit) {
                            return new AccountOperationResult(
                                    AccountOperationResult.Status.INSUFFICIENT_FUNDS, account);
                        }
                        return new AccountOperationResult(AccountOperationResult.Status.SUCCESS, account);
                    }
                }
            } catch (SQLException exception) {
                throw new AccountPersistenceException(
                        "Could not " + (deposit ? "deposit to" : "withdraw from")
                                + " account " + playerId + ".", exception);
            }
        }, databaseExecutor);
    }

    private EconomyAccount lockAccount(Connection connection, UUID playerId) throws SQLException {
        String sql = "SELECT player_uuid, balance, created_at, updated_at FROM "
                + TABLE_NAME + " WHERE player_uuid = ? FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerId.toString());
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? mapAccount(resultSet) : null;
            }
        }
    }

    private EconomyAccount selectAccount(Connection connection, UUID playerId) throws SQLException {
        String sql = "SELECT player_uuid, balance, created_at, updated_at FROM "
                + TABLE_NAME + " WHERE player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerId.toString());
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SQLException("Account disappeared during transfer: " + playerId);
                }
                return mapAccount(resultSet);
            }
        }
    }

    private static EconomyAccount mapAccount(ResultSet resultSet) throws SQLException {
        return new EconomyAccount(
                UUID.fromString(resultSet.getString("player_uuid")),
                resultSet.getBigDecimal("balance"),
                resultSet.getTimestamp("created_at").toInstant(),
                resultSet.getTimestamp("updated_at").toInstant()
        );
    }

    private static void requirePositive(BigDecimal amount, String name) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException(name + " must be greater than zero.");
        }
    }

    private static void requireNonNegative(BigDecimal amount, String name) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException(name + " cannot be null or negative.");
        }
    }

    @Override
    public void close() {
        if (ownedDataSource != null) {
            ownedDataSource.close();
        }
    }

    public static final class AccountPersistenceException extends RuntimeException {
        public AccountPersistenceException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
