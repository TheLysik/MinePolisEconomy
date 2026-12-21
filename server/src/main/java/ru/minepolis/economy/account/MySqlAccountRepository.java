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
    private static final String BANK_TABLE_NAME = "minepolis_bank_accounts";
    private static final BigDecimal MAX_ACCOUNT_BALANCE = new BigDecimal("999999999999999.9999");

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
                    DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """;
            try (Connection connection = dataSource.getConnection();
                 Statement statement = connection.createStatement()) {
                statement.execute(sql);
                statement.execute(transactionsSql);
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS minepolis_bank_accounts (
                            player_uuid CHAR(36) NOT NULL,
                            balance DECIMAL(19, 4) NOT NULL DEFAULT 0.0000,
                            created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                            updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                                ON UPDATE CURRENT_TIMESTAMP,
                            PRIMARY KEY (player_uuid),
                            CONSTRAINT chk_minepolis_bank_balance_non_negative CHECK (balance >= 0)
                        ) ENGINE=InnoDB
                        """);
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS minepolis_contracts (
                            id CHAR(36) NOT NULL,
                            creator_uuid CHAR(36) NOT NULL,
                            worker_uuid CHAR(36) NULL,
                            title VARCHAR(80) NOT NULL,
                            description VARCHAR(500) NOT NULL,
                            reward DECIMAL(19, 4) NOT NULL,
                            status VARCHAR(16) NOT NULL,
                            created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                            updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                                ON UPDATE CURRENT_TIMESTAMP,
                            accepted_at TIMESTAMP NULL,
                            submitted_at TIMESTAMP NULL,
                            completed_at TIMESTAMP NULL,
                            PRIMARY KEY (id),
                            INDEX idx_minepolis_contracts_status_created (status, created_at, id),
                            INDEX idx_minepolis_contracts_creator (creator_uuid, status, created_at),
                            INDEX idx_minepolis_contracts_worker (worker_uuid, status, updated_at),
                            CONSTRAINT chk_minepolis_contract_reward CHECK (reward > 0)
                        ) ENGINE=InnoDB
                        DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                        """);
                ensureTransactionReasonUtf8(connection, statement);
            } catch (SQLException exception) {
                throw new AccountPersistenceException("Could not initialize the accounts table.", exception);
            }
        }, databaseExecutor);
    }

    /**
     * Migrates installations where the transaction table was created with a
     * legacy charset (for example latin1). Existing transaction rows are kept.
     */
    private static void ensureTransactionReasonUtf8(Connection connection, Statement statement)
            throws SQLException {
        String charsetSql = """
                SELECT CHARACTER_SET_NAME
                FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE()
                  AND TABLE_NAME = 'minepolis_transactions'
                  AND COLUMN_NAME = 'reason'
                """;
        try (ResultSet resultSet = statement.executeQuery(charsetSql)) {
            if (!resultSet.next()) {
                throw new SQLException("Transaction reason column was not created.");
            }
            String charset = resultSet.getString(1);
            if (!"utf8mb4".equalsIgnoreCase(charset)) {
                statement.execute("""
                        ALTER TABLE minepolis_transactions
                        MODIFY reason VARCHAR(255)
                        CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL
                        """);
            }
        }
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
            UUID playerId, BigDecimal amount, boolean deposit, UUID actorId, String reason) {
        Objects.requireNonNull(playerId, "playerId");
        requirePositive(amount, "amount");
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    EconomyAccount before = lockAccount(connection, playerId);
                    if (before == null) {
                        connection.rollback();
                        return new AccountOperationResult(AccountOperationResult.Status.ACCOUNT_NOT_FOUND, null);
                    }
                    if (!deposit && before.balance().compareTo(amount) < 0) {
                        connection.rollback();
                        return new AccountOperationResult(AccountOperationResult.Status.INSUFFICIENT_FUNDS, before);
                    }
                    String sql = "UPDATE " + TABLE_NAME + " SET balance = "
                            + (deposit ? "balance + ?" : "balance - ?") + " WHERE player_uuid = ?";
                    try (PreparedStatement update = connection.prepareStatement(sql)) {
                        update.setBigDecimal(1, amount);
                        update.setString(2, playerId.toString());
                        if (update.executeUpdate() != 1) throw new SQLException("Unexpected balance update count.");
                    }
                    EconomyAccount after = selectAccount(connection, playerId);
                    insertTransaction(connection, UUID.randomUUID(), playerId, null, actorId,
                            deposit ? "ADMIN_DEPOSIT" : "ADMIN_WITHDRAW", amount,
                            before.balance(), after.balance(), reason);
                    connection.commit();
                    return new AccountOperationResult(AccountOperationResult.Status.SUCCESS, after);
                } catch (SQLException | RuntimeException exception) {
                    try { connection.rollback(); } catch (SQLException rollbackException) { exception.addSuppressed(rollbackException); }
                    throw exception;
                }
            } catch (SQLException exception) {
                throw new AccountPersistenceException("Could not change balance for " + playerId + ".", exception);
            }
        }, databaseExecutor);
    }


    @Override
    public CompletionStage<BigDecimal> getBankBalance(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        return CompletableFuture.supplyAsync(() -> {
            String ensureSql = "INSERT INTO " + BANK_TABLE_NAME
                    + " (player_uuid, balance) VALUES (?, 0.0000) "
                    + "ON DUPLICATE KEY UPDATE player_uuid = VALUES(player_uuid)";
            String selectSql = "SELECT balance FROM " + BANK_TABLE_NAME + " WHERE player_uuid = ?";
            try (Connection connection = dataSource.getConnection()) {
                try (PreparedStatement ensure = connection.prepareStatement(ensureSql)) {
                    ensure.setString(1, playerId.toString());
                    ensure.executeUpdate();
                }
                try (PreparedStatement select = connection.prepareStatement(selectSql)) {
                    select.setString(1, playerId.toString());
                    try (ResultSet resultSet = select.executeQuery()) {
                        if (!resultSet.next()) throw new SQLException("Bank account was not available after insert.");
                        return resultSet.getBigDecimal("balance");
                    }
                }
            } catch (SQLException exception) {
                throw new AccountPersistenceException("Could not load bank account " + playerId + ".", exception);
            }
        }, databaseExecutor);
    }

    @Override
    public CompletionStage<BankOperationResult> moveFundsToBank(
            UUID playerId, BigDecimal amount, boolean deposit, UUID actorId, String reason) {
        Objects.requireNonNull(playerId, "playerId");
        requirePositive(amount, "amount");
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    EconomyAccount walletBefore = lockAccount(connection, playerId);
                    if (walletBefore == null) {
                        connection.rollback();
                        return new BankOperationResult(BankOperationResult.Status.ACCOUNT_NOT_FOUND, null, null);
                    }

                    String ensureBankSql = "INSERT INTO " + BANK_TABLE_NAME
                            + " (player_uuid, balance) VALUES (?, 0.0000) "
                            + "ON DUPLICATE KEY UPDATE player_uuid = VALUES(player_uuid)";
                    try (PreparedStatement ensure = connection.prepareStatement(ensureBankSql)) {
                        ensure.setString(1, playerId.toString());
                        ensure.executeUpdate();
                    }

                    BigDecimal bankBefore = lockBankBalance(connection, playerId);
                    BigDecimal available = deposit ? walletBefore.balance() : bankBefore;
                    BigDecimal destinationBefore = deposit ? bankBefore : walletBefore.balance();
                    if (destinationBefore.add(amount).compareTo(MAX_ACCOUNT_BALANCE) > 0) {
                        connection.rollback();
                        return new BankOperationResult(
                                BankOperationResult.Status.INVALID_AMOUNT, walletBefore, bankBefore);
                    }
                    if (available.compareTo(amount) < 0) {
                        connection.rollback();
                        return new BankOperationResult(
                                BankOperationResult.Status.INSUFFICIENT_FUNDS, walletBefore, bankBefore);
                    }

                    String walletSql = "UPDATE " + TABLE_NAME + " SET balance = "
                            + (deposit ? "balance - ?" : "balance + ?") + " WHERE player_uuid = ?";
                    String bankSql = "UPDATE " + BANK_TABLE_NAME + " SET balance = "
                            + (deposit ? "balance + ?" : "balance - ?") + " WHERE player_uuid = ?";
                    try (PreparedStatement walletUpdate = connection.prepareStatement(walletSql);
                         PreparedStatement bankUpdate = connection.prepareStatement(bankSql)) {
                        walletUpdate.setBigDecimal(1, amount);
                        walletUpdate.setString(2, playerId.toString());
                        if (walletUpdate.executeUpdate() != 1) {
                            throw new SQLException("Unexpected wallet update count during bank operation.");
                        }
                        bankUpdate.setBigDecimal(1, amount);
                        bankUpdate.setString(2, playerId.toString());
                        if (bankUpdate.executeUpdate() != 1) {
                            throw new SQLException("Unexpected bank update count during bank operation.");
                        }
                    }

                    EconomyAccount walletAfter = selectAccount(connection, playerId);
                    BigDecimal bankAfter = selectBankBalance(connection, playerId);
                    insertTransaction(connection, UUID.randomUUID(), playerId, null, actorId,
                            deposit ? "BANK_DEPOSIT" : "BANK_WITHDRAW", amount,
                            walletBefore.balance(), walletAfter.balance(), reason);
                    connection.commit();
                    return new BankOperationResult(BankOperationResult.Status.SUCCESS, walletAfter, bankAfter);
                } catch (SQLException | RuntimeException exception) {
                    try {
                        connection.rollback();
                    } catch (SQLException rollbackException) {
                        exception.addSuppressed(rollbackException);
                    }
                    throw exception;
                }
            } catch (SQLException exception) {
                throw new AccountPersistenceException("Could not complete bank operation for " + playerId + ".", exception);
            }
        }, databaseExecutor);
    }

    private BigDecimal lockBankBalance(Connection connection, UUID playerId) throws SQLException {
        String sql = "SELECT balance FROM " + BANK_TABLE_NAME + " WHERE player_uuid = ? FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerId.toString());
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) throw new SQLException("Bank account disappeared during operation.");
                return resultSet.getBigDecimal("balance");
            }
        }
    }

    private BigDecimal selectBankBalance(Connection connection, UUID playerId) throws SQLException {
        String sql = "SELECT balance FROM " + BANK_TABLE_NAME + " WHERE player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerId.toString());
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) throw new SQLException("Bank account disappeared after update.");
                return resultSet.getBigDecimal("balance");
            }
        }
    }


    @Override
    public CompletionStage<ContractOperationResult> createContract(UUID creatorId, String title, String description, BigDecimal reward) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    EconomyAccount before = lockAccount(connection, creatorId);
                    if (before == null) {
                        connection.rollback();
                        return new ContractOperationResult(ContractOperationResult.Status.NOT_FOUND, null, null);
                    }
                    if (before.balance().compareTo(reward) < 0) {
                        connection.rollback();
                        return new ContractOperationResult(ContractOperationResult.Status.INSUFFICIENT_FUNDS, null, before);
                    }
                    try (PreparedStatement debit = connection.prepareStatement(
                            "UPDATE " + TABLE_NAME + " SET balance = balance - ? WHERE player_uuid = ? AND balance >= ?")) {
                        debit.setBigDecimal(1, reward);
                        debit.setString(2, creatorId.toString());
                        debit.setBigDecimal(3, reward);
                        if (debit.executeUpdate() != 1) throw new SQLException("Contract escrow debit failed.");
                    }
                    UUID id = UUID.randomUUID();
                    try (PreparedStatement insert = connection.prepareStatement(
                            "INSERT INTO minepolis_contracts (id, creator_uuid, title, description, reward, status) VALUES (?, ?, ?, ?, ?, 'OPEN')")) {
                        insert.setString(1, id.toString());
                        insert.setString(2, creatorId.toString());
                        insert.setString(3, title);
                        insert.setString(4, description);
                        insert.setBigDecimal(5, reward);
                        insert.executeUpdate();
                    }
                    EconomyAccount after = selectAccount(connection, creatorId);
                    insertTransaction(connection, id, creatorId, null, creatorId, "CONTRACT_ESCROW",
                            reward, before.balance(), after.balance(), "Резервирование награды по контракту");
                    EconomyContract contract = selectContract(connection, id);
                    connection.commit();
                    return new ContractOperationResult(ContractOperationResult.Status.SUCCESS, contract, after);
                } catch (SQLException | RuntimeException exception) {
                    try { connection.rollback(); } catch (SQLException rollbackException) { exception.addSuppressed(rollbackException); }
                    throw exception;
                }
            } catch (SQLException exception) {
                throw new AccountPersistenceException("Could not create contract for " + creatorId + ".", exception);
            }
        }, databaseExecutor);
    }

    @Override
    public CompletionStage<java.util.List<EconomyContract>> findContracts(UUID playerId, int filter, int limit) {
        if (filter < 0 || filter > 2 || limit < 1 || limit > 20) throw new IllegalArgumentException("Invalid contract query.");
        return CompletableFuture.supplyAsync(() -> {
            String condition = switch (filter) {
                case 0 -> "status = 'OPEN' AND creator_uuid <> ?";
                case 1 -> "creator_uuid = ?";
                default -> "worker_uuid = ?";
            };
            String sql = "SELECT * FROM minepolis_contracts WHERE " + condition + " ORDER BY created_at DESC, id DESC LIMIT ?";
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, playerId.toString());
                statement.setInt(2, limit);
                try (ResultSet rs = statement.executeQuery()) {
                    java.util.List<EconomyContract> result = new java.util.ArrayList<>();
                    while (rs.next()) result.add(mapContract(rs));
                    return java.util.List.copyOf(result);
                }
            } catch (SQLException exception) {
                throw new AccountPersistenceException("Could not load contracts for " + playerId + ".", exception);
            }
        }, databaseExecutor);
    }

    @Override
    public CompletionStage<ContractOperationResult> acceptContract(UUID id, UUID worker) {
        return changeContractState(id, worker, true);
    }

    @Override
    public CompletionStage<ContractOperationResult> submitContract(UUID id, UUID worker) {
        return changeContractState(id, worker, false);
    }

    private CompletionStage<ContractOperationResult> changeContractState(UUID id, UUID actor, boolean accept) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    EconomyContract current = lockContract(connection, id);
                    if (current == null) {
                        connection.rollback();
                        return new ContractOperationResult(ContractOperationResult.Status.NOT_FOUND, null, null);
                    }
                    if (accept) {
                        if (current.creatorId().equals(actor)) {
                            connection.rollback();
                            return new ContractOperationResult(ContractOperationResult.Status.SELF_ACCEPT, current, null);
                        }
                        if (current.status() != EconomyContract.Status.OPEN) {
                            connection.rollback();
                            return new ContractOperationResult(ContractOperationResult.Status.INVALID_STATUS, current, null);
                        }
                    } else {
                        if (!actor.equals(current.workerId())) {
                            connection.rollback();
                            return new ContractOperationResult(ContractOperationResult.Status.NOT_WORKER, current, null);
                        }
                        if (current.status() != EconomyContract.Status.ACCEPTED) {
                            connection.rollback();
                            return new ContractOperationResult(ContractOperationResult.Status.INVALID_STATUS, current, null);
                        }
                    }
                    String sql = accept
                            ? "UPDATE minepolis_contracts SET status = 'ACCEPTED', worker_uuid = ?, accepted_at = CURRENT_TIMESTAMP WHERE id = ?"
                            : "UPDATE minepolis_contracts SET status = 'SUBMITTED', submitted_at = CURRENT_TIMESTAMP WHERE id = ?";
                    try (PreparedStatement update = connection.prepareStatement(sql)) {
                        if (accept) {
                            update.setString(1, actor.toString());
                            update.setString(2, id.toString());
                        } else update.setString(1, id.toString());
                        if (update.executeUpdate() != 1) throw new SQLException("Contract state update failed.");
                    }
                    EconomyContract updated = selectContract(connection, id);
                    connection.commit();
                    return new ContractOperationResult(ContractOperationResult.Status.SUCCESS, updated, null);
                } catch (SQLException | RuntimeException exception) {
                    try { connection.rollback(); } catch (SQLException rollbackException) { exception.addSuppressed(rollbackException); }
                    throw exception;
                }
            } catch (SQLException exception) {
                throw new AccountPersistenceException("Could not update contract " + id + ".", exception);
            }
        }, databaseExecutor);
    }

    @Override
    public CompletionStage<ContractOperationResult> completeContract(UUID id, UUID creator) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    EconomyContract contract = lockContract(connection, id);
                    if (contract == null) {
                        connection.rollback();
                        return new ContractOperationResult(ContractOperationResult.Status.NOT_FOUND, null, null);
                    }
                    if (!creator.equals(contract.creatorId())) {
                        connection.rollback();
                        return new ContractOperationResult(ContractOperationResult.Status.NOT_OWNER, contract, null);
                    }
                    if (contract.status() != EconomyContract.Status.SUBMITTED || contract.workerId() == null) {
                        connection.rollback();
                        return new ContractOperationResult(ContractOperationResult.Status.INVALID_STATUS, contract, null);
                    }
                    EconomyAccount before = lockAccount(connection, contract.workerId());
                    if (before == null) {
                        connection.rollback();
                        return new ContractOperationResult(ContractOperationResult.Status.NOT_FOUND, contract, null);
                    }
                    if (before.balance().add(contract.reward()).compareTo(MAX_ACCOUNT_BALANCE) > 0) {
                        connection.rollback();
                        return new ContractOperationResult(ContractOperationResult.Status.BALANCE_LIMIT, contract, before);
                    }
                    try (PreparedStatement credit = connection.prepareStatement(
                            "UPDATE " + TABLE_NAME + " SET balance = balance + ? WHERE player_uuid = ?")) {
                        credit.setBigDecimal(1, contract.reward());
                        credit.setString(2, contract.workerId().toString());
                        if (credit.executeUpdate() != 1) throw new SQLException("Contract reward payout failed.");
                    }
                    try (PreparedStatement update = connection.prepareStatement(
                            "UPDATE minepolis_contracts SET status = 'COMPLETED', completed_at = CURRENT_TIMESTAMP WHERE id = ?")) {
                        update.setString(1, id.toString());
                        update.executeUpdate();
                    }
                    EconomyAccount after = selectAccount(connection, contract.workerId());
                    insertTransaction(connection, id, contract.workerId(), creator, creator, "CONTRACT_REWARD",
                            contract.reward(), before.balance(), after.balance(), "Оплата выполненного контракта");
                    EconomyContract completed = selectContract(connection, id);
                    connection.commit();
                    return new ContractOperationResult(ContractOperationResult.Status.SUCCESS, completed, after);
                } catch (SQLException | RuntimeException exception) {
                    try { connection.rollback(); } catch (SQLException rollbackException) { exception.addSuppressed(rollbackException); }
                    throw exception;
                }
            } catch (SQLException exception) {
                throw new AccountPersistenceException("Could not complete contract " + id + ".", exception);
            }
        }, databaseExecutor);
    }

    @Override
    public CompletionStage<ContractOperationResult> cancelContract(UUID id, UUID creator) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    EconomyContract contract = lockContract(connection, id);
                    if (contract == null) {
                        connection.rollback();
                        return new ContractOperationResult(ContractOperationResult.Status.NOT_FOUND, null, null);
                    }
                    if (!creator.equals(contract.creatorId())) {
                        connection.rollback();
                        return new ContractOperationResult(ContractOperationResult.Status.NOT_OWNER, contract, null);
                    }
                    if (contract.status() != EconomyContract.Status.OPEN) {
                        connection.rollback();
                        return new ContractOperationResult(ContractOperationResult.Status.INVALID_STATUS, contract, null);
                    }
                    EconomyAccount before = lockAccount(connection, creator);
                    if (before == null || before.balance().add(contract.reward()).compareTo(MAX_ACCOUNT_BALANCE) > 0) {
                        connection.rollback();
                        return new ContractOperationResult(ContractOperationResult.Status.BALANCE_LIMIT, contract, before);
                    }
                    try (PreparedStatement credit = connection.prepareStatement(
                            "UPDATE " + TABLE_NAME + " SET balance = balance + ? WHERE player_uuid = ?")) {
                        credit.setBigDecimal(1, contract.reward());
                        credit.setString(2, creator.toString());
                        if (credit.executeUpdate() != 1) throw new SQLException("Contract escrow refund failed.");
                    }
                    try (PreparedStatement update = connection.prepareStatement(
                            "UPDATE minepolis_contracts SET status = 'CANCELLED' WHERE id = ?")) {
                        update.setString(1, id.toString());
                        update.executeUpdate();
                    }
                    EconomyAccount after = selectAccount(connection, creator);
                    insertTransaction(connection, id, creator, null, creator, "CONTRACT_REFUND",
                            contract.reward(), before.balance(), after.balance(), "Возврат резерва контракта");
                    EconomyContract cancelled = selectContract(connection, id);
                    connection.commit();
                    return new ContractOperationResult(ContractOperationResult.Status.SUCCESS, cancelled, after);
                } catch (SQLException | RuntimeException exception) {
                    try { connection.rollback(); } catch (SQLException rollbackException) { exception.addSuppressed(rollbackException); }
                    throw exception;
                }
            } catch (SQLException exception) {
                throw new AccountPersistenceException("Could not cancel contract " + id + ".", exception);
            }
        }, databaseExecutor);
    }

    private EconomyContract lockContract(Connection connection, UUID id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM minepolis_contracts WHERE id = ? FOR UPDATE")) {
            statement.setString(1, id.toString());
            try (ResultSet rs = statement.executeQuery()) { return rs.next() ? mapContract(rs) : null; }
        }
    }

    private EconomyContract selectContract(Connection connection, UUID id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM minepolis_contracts WHERE id = ?")) {
            statement.setString(1, id.toString());
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) throw new SQLException("Contract disappeared: " + id);
                return mapContract(rs);
            }
        }
    }

    private static EconomyContract mapContract(ResultSet rs) throws SQLException {
        String worker = rs.getString("worker_uuid");
        java.sql.Timestamp accepted = rs.getTimestamp("accepted_at");
        java.sql.Timestamp submitted = rs.getTimestamp("submitted_at");
        java.sql.Timestamp completed = rs.getTimestamp("completed_at");
        return new EconomyContract(
                UUID.fromString(rs.getString("id")), UUID.fromString(rs.getString("creator_uuid")),
                worker == null ? null : UUID.fromString(worker), rs.getString("title"), rs.getString("description"),
                rs.getBigDecimal("reward"), EconomyContract.Status.valueOf(rs.getString("status")),
                rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant(),
                accepted == null ? null : accepted.toInstant(), submitted == null ? null : submitted.toInstant(),
                completed == null ? null : completed.toInstant());
    }

    @Override
    public CompletionStage<java.util.List<EconomyTransaction>> findRecentTransactions(UUID playerId, int limit, int offset) {
        Objects.requireNonNull(playerId, "playerId");
        if (limit < 1 || limit > 100 || offset < 0) throw new IllegalArgumentException("Invalid transaction page.");
        return CompletableFuture.supplyAsync(() -> {
            String sql = "SELECT id, operation_id, player_uuid, counterparty_uuid, actor_uuid, type, "
                    + "amount, balance_before, balance_after, reason, created_at FROM minepolis_transactions "
                    + "WHERE player_uuid = ? ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?";
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, playerId.toString());
                statement.setInt(2, limit);
                statement.setInt(3, offset);
                try (ResultSet rs = statement.executeQuery()) {
                    java.util.List<EconomyTransaction> entries = new java.util.ArrayList<>();
                    while (rs.next()) {
                        String counterparty = rs.getString("counterparty_uuid");
                        String actor = rs.getString("actor_uuid");
                        entries.add(new EconomyTransaction(
                                UUID.fromString(rs.getString("id")), UUID.fromString(rs.getString("operation_id")),
                                UUID.fromString(rs.getString("player_uuid")),
                                counterparty == null ? null : UUID.fromString(counterparty),
                                actor == null ? null : UUID.fromString(actor), rs.getString("type"),
                                rs.getBigDecimal("amount"), rs.getBigDecimal("balance_before"),
                                rs.getBigDecimal("balance_after"), rs.getString("reason"),
                                rs.getTimestamp("created_at").toInstant()));
                    }
                    return java.util.List.copyOf(entries);
                }
            } catch (SQLException exception) {
                throw new AccountPersistenceException("Could not load transaction history for " + playerId + ".", exception);
            }
        }, databaseExecutor);
    }

    private void insertTransaction(Connection connection, UUID operationId, UUID playerId,
            UUID counterpartyId, UUID actorId, String type, BigDecimal amount,
            BigDecimal before, BigDecimal after, String reason) throws SQLException {
        String sql = "INSERT INTO minepolis_transactions (id, operation_id, player_uuid, counterparty_uuid, "
                + "actor_uuid, type, amount, balance_before, balance_after, reason) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        String safeReason = reason == null || reason.isBlank() ? "Без указания причины" : reason.trim();
        if (safeReason.length() > 255) safeReason = safeReason.substring(0, 255);
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, UUID.randomUUID().toString());
            statement.setString(2, operationId.toString());
            statement.setString(3, playerId.toString());
            statement.setString(4, counterpartyId == null ? null : counterpartyId.toString());
            statement.setString(5, actorId == null ? null : actorId.toString());
            statement.setString(6, type);
            statement.setBigDecimal(7, amount);
            statement.setBigDecimal(8, before);
            statement.setBigDecimal(9, after);
            statement.setString(10, safeReason);
            statement.executeUpdate();
        }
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
