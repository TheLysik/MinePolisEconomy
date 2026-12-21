package ru.minepolis.economy.cosmetics;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;

/**
 * MySQL persistence for cosmetics. All SQL runs on the database executor.
 * Purchases debit the wallet and grant ownership in one transaction.
 */
public final class MySqlCosmeticsRepository {
    private static final String OWNED_TABLE = "minepolis_cosmetics_owned";
    private static final String LOADOUT_TABLE = "minepolis_cosmetics_loadout";
    private static final String ACCOUNT_TABLE = "minepolis_accounts";
    private final DataSource dataSource;
    private final Executor databaseExecutor;

    public MySqlCosmeticsRepository(DataSource dataSource, Executor databaseExecutor) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.databaseExecutor = Objects.requireNonNull(databaseExecutor, "databaseExecutor");
    }

    public CompletionStage<Void> initializeSchema() {
        return CompletableFuture.runAsync(() -> {
            try (Connection connection = dataSource.getConnection();
                 Statement statement = connection.createStatement()) {
                statement.execute("""
                    CREATE TABLE IF NOT EXISTS minepolis_cosmetics_owned (
                        player_uuid CHAR(36) NOT NULL,
                        accessory_id VARCHAR(48) NOT NULL,
                        purchased_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        PRIMARY KEY (player_uuid, accessory_id),
                        INDEX idx_minepolis_cosmetics_owned_player (player_uuid)
                    ) ENGINE=InnoDB
                    """);
                statement.execute("""
                    CREATE TABLE IF NOT EXISTS minepolis_cosmetics_loadout (
                        player_uuid CHAR(36) NOT NULL,
                        equipped_accessory_id VARCHAR(48) NULL,
                        updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                            ON UPDATE CURRENT_TIMESTAMP,
                        PRIMARY KEY (player_uuid)
                    ) ENGINE=InnoDB
                    """);
            } catch (SQLException exception) {
                throw new IllegalStateException("Could not initialize cosmetics schema.", exception);
            }
        }, databaseExecutor);
    }

    public CompletionStage<PurchaseResult> purchase(UUID playerId, String accessoryId, int price) {
        Objects.requireNonNull(playerId, "playerId");
        requireAccessoryId(accessoryId);
        if (price < 0) throw new IllegalArgumentException("Price cannot be negative.");

        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    BigDecimal balance;
                    try (PreparedStatement lock = connection.prepareStatement(
                            "SELECT balance FROM " + ACCOUNT_TABLE + " WHERE player_uuid = ? FOR UPDATE")) {
                        lock.setString(1, playerId.toString());
                        try (ResultSet result = lock.executeQuery()) {
                            if (!result.next()) {
                                connection.rollback();
                                return new PurchaseResult(PurchaseStatus.ACCOUNT_NOT_FOUND, null);
                            }
                            balance = result.getBigDecimal(1);
                        }
                    }

                    try (PreparedStatement owned = connection.prepareStatement(
                            "SELECT 1 FROM " + OWNED_TABLE + " WHERE player_uuid = ? AND accessory_id = ?")) {
                        owned.setString(1, playerId.toString());
                        owned.setString(2, accessoryId);
                        try (ResultSet result = owned.executeQuery()) {
                            if (result.next()) {
                                connection.rollback();
                                return new PurchaseResult(PurchaseStatus.ALREADY_OWNED, balance);
                            }
                        }
                    }

                    BigDecimal cost = BigDecimal.valueOf(price);
                    if (balance.compareTo(cost) < 0) {
                        connection.rollback();
                        return new PurchaseResult(PurchaseStatus.INSUFFICIENT_FUNDS, balance);
                    }

                    BigDecimal updatedBalance = balance.subtract(cost);
                    try (PreparedStatement debit = connection.prepareStatement(
                            "UPDATE " + ACCOUNT_TABLE + " SET balance = ? WHERE player_uuid = ? AND balance >= ?")) {
                        debit.setBigDecimal(1, updatedBalance);
                        debit.setString(2, playerId.toString());
                        debit.setBigDecimal(3, cost);
                        if (debit.executeUpdate() != 1) throw new SQLException("Wallet debit failed.");
                    }
                    try (PreparedStatement grant = connection.prepareStatement(
                            "INSERT INTO " + OWNED_TABLE + " (player_uuid, accessory_id) VALUES (?, ?)")) {
                        grant.setString(1, playerId.toString());
                        grant.setString(2, accessoryId);
                        grant.executeUpdate();
                    }
                    try (PreparedStatement transaction = connection.prepareStatement("""
                            INSERT INTO minepolis_transactions
                            (id, operation_id, player_uuid, counterparty_uuid, actor_uuid, type,
                             amount, balance_before, balance_after, reason)
                            VALUES (?, ?, ?, NULL, NULL, 'COSMETIC_PURCHASE', ?, ?, ?, ?)
                            """)) {
                        String operationId = UUID.randomUUID().toString();
                        transaction.setString(1, UUID.randomUUID().toString());
                        transaction.setString(2, operationId);
                        transaction.setString(3, playerId.toString());
                        transaction.setBigDecimal(4, cost);
                        transaction.setBigDecimal(5, balance);
                        transaction.setBigDecimal(6, updatedBalance);
                        transaction.setString(7, "Покупка аксессуара: " + accessoryId);
                        transaction.executeUpdate();
                    }
                    connection.commit();
                    return new PurchaseResult(PurchaseStatus.SUCCESS, updatedBalance);
                } catch (SQLException | RuntimeException exception) {
                    try { connection.rollback(); } catch (SQLException rollback) { exception.addSuppressed(rollback); }
                    throw exception;
                }
            } catch (SQLException exception) {
                throw new IllegalStateException("Could not purchase cosmetic " + accessoryId + ".", exception);
            }
        }, databaseExecutor);
    }

    /** Replaces the player's only equipped accessory. */
    public CompletionStage<EquipStatus> equip(UUID playerId, String accessoryId) {
        Objects.requireNonNull(playerId, "playerId");
        requireAccessoryId(accessoryId);
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    try (PreparedStatement owned = connection.prepareStatement(
                            "SELECT 1 FROM " + OWNED_TABLE + " WHERE player_uuid = ? AND accessory_id = ?")) {
                        owned.setString(1, playerId.toString());
                        owned.setString(2, accessoryId);
                        try (ResultSet result = owned.executeQuery()) {
                            if (!result.next()) {
                                connection.rollback();
                                return EquipStatus.NOT_OWNED;
                            }
                        }
                    }
                    try (PreparedStatement upsert = connection.prepareStatement("""
                            INSERT INTO minepolis_cosmetics_loadout (player_uuid, equipped_accessory_id)
                            VALUES (?, ?)
                            ON DUPLICATE KEY UPDATE equipped_accessory_id = VALUES(equipped_accessory_id)
                            """)) {
                        upsert.setString(1, playerId.toString());
                        upsert.setString(2, accessoryId);
                        upsert.executeUpdate();
                    }
                    connection.commit();
                    return EquipStatus.SUCCESS;
                } catch (SQLException | RuntimeException exception) {
                    try { connection.rollback(); } catch (SQLException rollback) { exception.addSuppressed(rollback); }
                    throw exception;
                }
            } catch (SQLException exception) {
                throw new IllegalStateException("Could not equip cosmetic " + accessoryId + ".", exception);
            }
        }, databaseExecutor);
    }

    public CompletionStage<Void> unequip(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        return CompletableFuture.runAsync(() -> {
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement update = connection.prepareStatement(
                         "UPDATE " + LOADOUT_TABLE + " SET equipped_accessory_id = NULL WHERE player_uuid = ?")) {
                update.setString(1, playerId.toString());
                update.executeUpdate();
            } catch (SQLException exception) {
                throw new IllegalStateException("Could not unequip cosmetic.", exception);
            }
        }, databaseExecutor);
    }

    public CompletionStage<CollectionSnapshot> load(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        return CompletableFuture.supplyAsync(() -> {
            List<String> owned = new ArrayList<>();
            String equipped = null;
            try (Connection connection = dataSource.getConnection()) {
                try (PreparedStatement query = connection.prepareStatement(
                        "SELECT accessory_id FROM " + OWNED_TABLE + " WHERE player_uuid = ? ORDER BY purchased_at, accessory_id")) {
                    query.setString(1, playerId.toString());
                    try (ResultSet result = query.executeQuery()) {
                        while (result.next()) owned.add(result.getString(1));
                    }
                }
                try (PreparedStatement query = connection.prepareStatement(
                        "SELECT equipped_accessory_id FROM " + LOADOUT_TABLE + " WHERE player_uuid = ?")) {
                    query.setString(1, playerId.toString());
                    try (ResultSet result = query.executeQuery()) {
                        if (result.next()) equipped = result.getString(1);
                    }
                }
                return new CollectionSnapshot(owned, equipped);
            } catch (SQLException exception) {
                throw new IllegalStateException("Could not load cosmetics.", exception);
            }
        }, databaseExecutor);
    }

    private static void requireAccessoryId(String id) {
        if (id == null || !id.matches("[a-z0-9_]{2,48}"))
            throw new IllegalArgumentException("Invalid accessory id.");
    }

    public enum PurchaseStatus { SUCCESS, ACCOUNT_NOT_FOUND, ALREADY_OWNED, INSUFFICIENT_FUNDS }
    public enum EquipStatus { SUCCESS, NOT_OWNED }
    public record PurchaseResult(PurchaseStatus status, BigDecimal balance) { }
    public record CollectionSnapshot(List<String> ownedAccessoryIds, String equippedAccessoryId) {
        public CollectionSnapshot {
            ownedAccessoryIds = List.copyOf(ownedAccessoryIds);
        }
    }
}
