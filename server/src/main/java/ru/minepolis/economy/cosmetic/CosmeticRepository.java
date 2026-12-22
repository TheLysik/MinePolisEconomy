package ru.minepolis.economy.cosmetic;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;

/** MySQL persistence for owned cosmetics and the single equipped cosmetic slot. */
public final class CosmeticRepository {
    private final DataSource dataSource;
    private final Executor databaseExecutor;

    public CosmeticRepository(DataSource dataSource, Executor databaseExecutor) {
        this.dataSource = java.util.Objects.requireNonNull(dataSource, "dataSource");
        this.databaseExecutor = java.util.Objects.requireNonNull(databaseExecutor, "databaseExecutor");
    }

    public CompletionStage<Void> initializeSchema() {
        return CompletableFuture.runAsync(() -> {
            try (Connection connection = dataSource.getConnection();
                 var statement = connection.createStatement()) {
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS minepolis_cosmetic_owned (
                        player_uuid CHAR(36) NOT NULL,
                        cosmetic_id VARCHAR(32) NOT NULL,
                        purchased_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        PRIMARY KEY (player_uuid, cosmetic_id),
                        INDEX idx_cosmetic_owner (player_uuid)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                    """);
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS minepolis_cosmetic_equipped (
                        player_uuid CHAR(36) NOT NULL PRIMARY KEY,
                        cosmetic_id VARCHAR(32) NOT NULL,
                        equipped_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                            ON UPDATE CURRENT_TIMESTAMP
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                    """);
            } catch (SQLException exception) {
                throw new CosmeticPersistenceException("Could not initialize cosmetic tables.", exception);
            }
        }, databaseExecutor);
    }

    public CompletionStage<List<String>> findOwned(UUID playerId) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement(
                         "SELECT cosmetic_id FROM minepolis_cosmetic_owned WHERE player_uuid = ? ORDER BY purchased_at")) {
                statement.setString(1, playerId.toString());
                try (ResultSet rs = statement.executeQuery()) {
                    List<String> ids = new ArrayList<>();
                    while (rs.next()) ids.add(rs.getString(1));
                    return List.copyOf(ids);
                }
            } catch (SQLException exception) {
                throw new CosmeticPersistenceException("Could not load owned cosmetics.", exception);
            }
        }, databaseExecutor);
    }

    /** Returns false if the player already owns the item. */
    public CompletionStage<Boolean> grantIfAbsent(UUID playerId, String cosmeticId) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement(
                         "INSERT IGNORE INTO minepolis_cosmetic_owned(player_uuid, cosmetic_id) VALUES(?, ?)")) {
                statement.setString(1, playerId.toString());
                statement.setString(2, cosmeticId);
                return statement.executeUpdate() == 1;
            } catch (SQLException exception) {
                throw new CosmeticPersistenceException("Could not grant cosmetic.", exception);
            }
        }, databaseExecutor);
    }

    public CompletionStage<Optional<String>> findEquipped(UUID playerId) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement(
                         "SELECT cosmetic_id FROM minepolis_cosmetic_equipped WHERE player_uuid = ?")) {
                statement.setString(1, playerId.toString());
                try (ResultSet rs = statement.executeQuery()) {
                    return rs.next() ? Optional.of(rs.getString(1)) : Optional.empty();
                }
            } catch (SQLException exception) {
                throw new CosmeticPersistenceException("Could not load equipped cosmetic.", exception);
            }
        }, databaseExecutor);
    }

    /** The database row itself enforces exactly one equipped accessory per player. */
    public CompletionStage<Boolean> equip(UUID playerId, String cosmeticId) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    try (PreparedStatement owned = connection.prepareStatement(
                            "SELECT cosmetic_id FROM minepolis_cosmetic_owned WHERE player_uuid = ? AND cosmetic_id = ? FOR UPDATE")) {
                        owned.setString(1, playerId.toString());
                        owned.setString(2, cosmeticId);
                        try (ResultSet rs = owned.executeQuery()) {
                            if (!rs.next()) { connection.rollback(); return false; }
                        }
                    }
                    try (PreparedStatement upsert = connection.prepareStatement(
                            "INSERT INTO minepolis_cosmetic_equipped(player_uuid, cosmetic_id) VALUES(?, ?) " +
                                    "ON DUPLICATE KEY UPDATE cosmetic_id = VALUES(cosmetic_id)")) {
                        upsert.setString(1, playerId.toString());
                        upsert.setString(2, cosmeticId);
                        upsert.executeUpdate();
                    }
                    connection.commit();
                    return true;
                } catch (SQLException | RuntimeException exception) {
                    try { connection.rollback(); } catch (SQLException rollback) { exception.addSuppressed(rollback); }
                    throw exception;
                }
            } catch (SQLException exception) {
                throw new CosmeticPersistenceException("Could not equip cosmetic.", exception);
            }
        }, databaseExecutor);
    }



    public CompletionStage<Map<UUID, String>> findEquippedForPlayers(List<UUID> playerIds) {
        if (playerIds == null || playerIds.size() > 256) throw new IllegalArgumentException("Invalid online player list.");
        if (playerIds.isEmpty()) return CompletableFuture.completedFuture(Map.of());
        return CompletableFuture.supplyAsync(() -> {
            String placeholders = String.join(",", java.util.Collections.nCopies(playerIds.size(), "?"));
            String sql = "SELECT player_uuid, cosmetic_id FROM minepolis_cosmetic_equipped WHERE player_uuid IN (" + placeholders + ")";
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                for (int i = 0; i < playerIds.size(); i++) statement.setString(i + 1, playerIds.get(i).toString());
                try (ResultSet rs = statement.executeQuery()) {
                    Map<UUID, String> equipped = new LinkedHashMap<>();
                    while (rs.next()) equipped.put(UUID.fromString(rs.getString(1)), rs.getString(2));
                    return Map.copyOf(equipped);
                }
            } catch (SQLException exception) {
                throw new CosmeticPersistenceException("Could not load online equipped cosmetics.", exception);
            }
        }, databaseExecutor);
    }

    public CompletionStage<Map<UUID, String>> findAllEquipped() {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement(
                         "SELECT player_uuid, cosmetic_id FROM minepolis_cosmetic_equipped LIMIT 256");
                 ResultSet rs = statement.executeQuery()) {
                Map<UUID, String> equipped = new LinkedHashMap<>();
                while (rs.next()) equipped.put(UUID.fromString(rs.getString(1)), rs.getString(2));
                return Map.copyOf(equipped);
            } catch (SQLException exception) {
                throw new CosmeticPersistenceException("Could not load equipped cosmetics.", exception);
            }
        }, databaseExecutor);
    }

    public CompletionStage<Void> unequip(UUID playerId) {
        return CompletableFuture.runAsync(() -> {
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement(
                         "DELETE FROM minepolis_cosmetic_equipped WHERE player_uuid = ?")) {
                statement.setString(1, playerId.toString());
                statement.executeUpdate();
            } catch (SQLException exception) {
                throw new CosmeticPersistenceException("Could not unequip cosmetic.", exception);
            }
        }, databaseExecutor);
    }

    public static final class CosmeticPersistenceException extends RuntimeException {
        public CosmeticPersistenceException(String message, Throwable cause) { super(message, cause); }
    }
}
