package ru.minepolis.economy.account;

import ru.minepolis.common.EconomyMessage;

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
 * Persistence for fixed-supply account-bound offers.
 *
 * Every purchase locks the offer row and the buyer's wallet in one InnoDB
 * transaction. The offer row lock is the serialization point for assigning
 * immutable serial numbers and preventing overselling the final copy.
 */
public final class RestrictedOfferService {
    private static final String OFFERS = "minepolis_restricted_offers";
    private static final String OWNERSHIP = "minepolis_restricted_offer_ownership";
    private static final String ACCOUNTS = "minepolis_accounts";
    private static final BigDecimal MAX_PRICE = new BigDecimal("999999999999999.9999");

    private final DataSource dataSource;
    private final Executor executor;

    public RestrictedOfferService(DataSource dataSource, Executor executor) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    public CompletionStage<Void> initializeSchema() {
        return CompletableFuture.runAsync(() -> {
            try (Connection connection = dataSource.getConnection();
                 Statement statement = connection.createStatement()) {
                statement.execute("""
                    CREATE TABLE IF NOT EXISTS minepolis_restricted_offers (
                        id CHAR(36) NOT NULL,
                        cosmetic_key VARCHAR(64) NOT NULL,
                        title VARCHAR(80) NOT NULL,
                        description VARCHAR(240) NOT NULL,
                        rarity VARCHAR(24) NOT NULL,
                        price DECIMAL(19,4) NOT NULL,
                        total_supply INT NOT NULL,
                        sold_count INT NOT NULL DEFAULT 0,
                        status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
                        created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                        PRIMARY KEY (id),
                        UNIQUE KEY uq_minepolis_offer_cosmetic (cosmetic_key),
                        INDEX idx_minepolis_offer_status (status, created_at),
                        CONSTRAINT chk_minepolis_offer_price CHECK (price > 0),
                        CONSTRAINT chk_minepolis_offer_supply CHECK (total_supply > 0 AND sold_count >= 0 AND sold_count <= total_supply)
                    ) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
                statement.execute("""
                    CREATE TABLE IF NOT EXISTS minepolis_restricted_offer_ownership (
                        id BIGINT NOT NULL AUTO_INCREMENT,
                        offer_id CHAR(36) NOT NULL,
                        player_uuid CHAR(36) NOT NULL,
                        serial_number INT NOT NULL,
                        purchase_price DECIMAL(19,4) NOT NULL,
                        purchase_operation_id CHAR(36) NOT NULL,
                        purchased_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        PRIMARY KEY (id),
                        UNIQUE KEY uq_minepolis_offer_owner (offer_id, player_uuid),
                        UNIQUE KEY uq_minepolis_offer_serial (offer_id, serial_number),
                        UNIQUE KEY uq_minepolis_offer_operation (purchase_operation_id),
                        INDEX idx_minepolis_offer_player (player_uuid, purchased_at),
                        CONSTRAINT fk_minepolis_offer_ownership_offer FOREIGN KEY (offer_id)
                            REFERENCES minepolis_restricted_offers(id)
                    ) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
            } catch (SQLException exception) {
                throw new RestrictedOfferPersistenceException("Could not initialize restricted offers.", exception);
            }
        }, executor);
    }

    public CompletionStage<List<EconomyMessage.RestrictedOfferEntry>> findOffers(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        return CompletableFuture.supplyAsync(() -> {
            String sql = """
                SELECT o.id, o.cosmetic_key, o.title, o.description, o.rarity, o.price,
                       o.total_supply, o.sold_count, o.status, own.serial_number
                FROM minepolis_restricted_offers o
                LEFT JOIN minepolis_restricted_offer_ownership own
                  ON own.offer_id = o.id AND own.player_uuid = ?
                WHERE o.status <> 'ARCHIVED'
                ORDER BY CASE o.status WHEN 'ACTIVE' THEN 0 WHEN 'SOLD_OUT' THEN 1 ELSE 2 END,
                         o.created_at DESC
                LIMIT 20
                """;
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, playerId.toString());
                try (ResultSet rs = statement.executeQuery()) {
                    List<EconomyMessage.RestrictedOfferEntry> entries = new ArrayList<>();
                    while (rs.next()) {
                        int serial = rs.getInt("serial_number");
                        Integer ownedSerial = rs.wasNull() ? null : serial;
                        entries.add(new EconomyMessage.RestrictedOfferEntry(
                                UUID.fromString(rs.getString("id")),
                                rs.getString("cosmetic_key"),
                                rs.getString("title"),
                                rs.getString("description"),
                                rs.getString("rarity"),
                                rs.getBigDecimal("price").stripTrailingZeros().toPlainString(),
                                rs.getInt("total_supply"),
                                rs.getInt("sold_count"),
                                rs.getString("status"),
                                ownedSerial));
                    }
                    return List.copyOf(entries);
                }
            } catch (SQLException exception) {
                throw new RestrictedOfferPersistenceException("Could not load restricted offers.", exception);
            }
        }, executor);
    }

    public CompletionStage<PurchaseResult> purchase(UUID playerId, UUID offerId, UUID operationId) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(offerId, "offerId");
        Objects.requireNonNull(operationId, "operationId");
        return CompletableFuture.supplyAsync(() -> purchaseBlocking(playerId, offerId, operationId), executor);
    }

    private PurchaseResult purchaseBlocking(UUID playerId, UUID offerId, UUID operationId) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                BigDecimal price;
                int totalSupply;
                int soldCount;
                String status;
                String offerSql = "SELECT price, total_supply, sold_count, status FROM " + OFFERS + " WHERE id = ? FOR UPDATE";
                try (PreparedStatement statement = connection.prepareStatement(offerSql)) {
                    statement.setString(1, offerId.toString());
                    try (ResultSet rs = statement.executeQuery()) {
                        if (!rs.next()) {
                            connection.rollback();
                            return new PurchaseResult("NOT_FOUND", null, null);
                        }
                        price = rs.getBigDecimal("price");
                        totalSupply = rs.getInt("total_supply");
                        soldCount = rs.getInt("sold_count");
                        status = rs.getString("status");
                    }
                }

                Integer existingSerial = findOwnedSerial(connection, offerId, playerId);
                if (existingSerial != null) {
                    BigDecimal balance = lockWallet(connection, playerId);
                    connection.rollback();
                    return new PurchaseResult("ALREADY_OWNED", existingSerial, balance);
                }
                if (!"ACTIVE".equals(status)) {
                    connection.rollback();
                    return new PurchaseResult("SOLD_OUT".equals(status) ? "SOLD_OUT" : "UNAVAILABLE", null, null);
                }
                if (soldCount >= totalSupply) {
                    connection.rollback();
                    return new PurchaseResult("SOLD_OUT", null, null);
                }

                BigDecimal before = lockWallet(connection, playerId);
                if (before == null) {
                    connection.rollback();
                    return new PurchaseResult("ACCOUNT_NOT_FOUND", null, null);
                }
                if (before.compareTo(price) < 0) {
                    connection.rollback();
                    return new PurchaseResult("INSUFFICIENT_FUNDS", null, before);
                }

                BigDecimal after = before.subtract(price);
                try (PreparedStatement update = connection.prepareStatement(
                        "UPDATE minepolis_accounts SET balance = ?, updated_at = CURRENT_TIMESTAMP WHERE player_uuid = ?")) {
                    update.setBigDecimal(1, after);
                    update.setString(2, playerId.toString());
                    if (update.executeUpdate() != 1) throw new SQLException("Wallet update count was not one.");
                }

                int serial = soldCount + 1;
                String updateOffer = "UPDATE " + OFFERS
                        + " SET sold_count = ?, status = ? WHERE id = ? AND sold_count = ?";
                try (PreparedStatement update = connection.prepareStatement(updateOffer)) {
                    update.setInt(1, serial);
                    update.setString(2, serial >= totalSupply ? "SOLD_OUT" : "ACTIVE");
                    update.setString(3, offerId.toString());
                    update.setInt(4, soldCount);
                    if (update.executeUpdate() != 1) throw new SQLException("Offer stock changed unexpectedly.");
                }

                try (PreparedStatement insert = connection.prepareStatement("""
                        INSERT INTO minepolis_restricted_offer_ownership
                            (offer_id, player_uuid, serial_number, purchase_price, purchase_operation_id)
                        VALUES (?, ?, ?, ?, ?)
                        """)) {
                    insert.setString(1, offerId.toString());
                    insert.setString(2, playerId.toString());
                    insert.setInt(3, serial);
                    insert.setBigDecimal(4, price);
                    insert.setString(5, operationId.toString());
                    insert.executeUpdate();
                }

                try (PreparedStatement transaction = connection.prepareStatement("""
                        INSERT INTO minepolis_transactions
                            (id, operation_id, player_uuid, counterparty_uuid, actor_uuid, type,
                             amount, balance_before, balance_after, reason)
                        VALUES (?, ?, ?, NULL, NULL, 'RESTRICTED_OFFER', ?, ?, ?, ?)
                        """)) {
                    transaction.setString(1, UUID.randomUUID().toString());
                    transaction.setString(2, operationId.toString());
                    transaction.setString(3, playerId.toString());
                    transaction.setBigDecimal(4, price);
                    transaction.setBigDecimal(5, before);
                    transaction.setBigDecimal(6, after);
                    transaction.setString(7, "Покупка ограниченного предложения " + offerId);
                    transaction.executeUpdate();
                }

                connection.commit();
                return new PurchaseResult("SUCCESS", serial, after);
            } catch (SQLException | RuntimeException exception) {
                try { connection.rollback(); } catch (SQLException rollback) { exception.addSuppressed(rollback); }
                throw exception;
            } finally {
                try { connection.setAutoCommit(true); } catch (SQLException ignored) { }
            }
        } catch (SQLException exception) {
            throw new RestrictedOfferPersistenceException("Could not purchase restricted offer.", exception);
        }
    }

    private static Integer findOwnedSerial(Connection connection, UUID offerId, UUID playerId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT serial_number FROM " + OWNERSHIP + " WHERE offer_id = ? AND player_uuid = ?")) {
            statement.setString(1, offerId.toString());
            statement.setString(2, playerId.toString());
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getInt(1) : null;
            }
        }
    }

    private static BigDecimal lockWallet(Connection connection, UUID playerId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT balance FROM " + ACCOUNTS + " WHERE player_uuid = ? FOR UPDATE")) {
            statement.setString(1, playerId.toString());
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getBigDecimal(1) : null;
            }
        }
    }

    public CompletionStage<UUID> createOffer(String cosmeticKey, String title, String description,
                                              String rarity, BigDecimal price, int supply) {
        if (cosmeticKey == null || !cosmeticKey.matches("[a-zA-Z0-9_.-]{2,64}")
                || title == null || title.isBlank() || title.length() > 80
                || description == null || description.isBlank() || description.length() > 240
                || rarity == null || !rarity.matches("[A-Z_]{3,24}")
                || price == null || price.signum() <= 0 || price.compareTo(MAX_PRICE) > 0
                || supply < 1 || supply > 1_000_000) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid restricted offer data."));
        }
        UUID id = UUID.randomUUID();
        return CompletableFuture.runAsync(() -> {
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO minepolis_restricted_offers
                        (id, cosmetic_key, title, description, rarity, price, total_supply, sold_count, status)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 0, 'ACTIVE')
                    """)) {
                statement.setString(1, id.toString());
                statement.setString(2, cosmeticKey);
                statement.setString(3, title);
                statement.setString(4, description);
                statement.setString(5, rarity);
                statement.setBigDecimal(6, price);
                statement.setInt(7, supply);
                statement.executeUpdate();
            } catch (SQLException exception) {
                throw new RestrictedOfferPersistenceException("Could not create restricted offer.", exception);
            }
        }, executor).thenApply(ignored -> id);
    }

    public CompletionStage<Boolean> changeStatus(UUID offerId, String action) {
        Objects.requireNonNull(offerId, "offerId");
        if (!List.of("ENABLE", "DISABLE", "ARCHIVE").contains(action))
            return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid offer action."));
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try (PreparedStatement select = connection.prepareStatement(
                        "SELECT status, sold_count, total_supply FROM " + OFFERS + " WHERE id = ? FOR UPDATE")) {
                    select.setString(1, offerId.toString());
                    try (ResultSet rs = select.executeQuery()) {
                        if (!rs.next()) { connection.rollback(); return false; }
                        String current = rs.getString("status");
                        int sold = rs.getInt("sold_count");
                        int supply = rs.getInt("total_supply");
                        String next = switch (action) {
                            case "DISABLE" -> "DISABLED";
                            case "ARCHIVE" -> "ARCHIVED";
                            case "ENABLE" -> "DISABLED".equals(current) && sold < supply ? "ACTIVE" : current;
                            default -> current;
                        };
                        if ("ARCHIVED".equals(current) || "SOLD_OUT".equals(current)) next = current;
                        try (PreparedStatement update = connection.prepareStatement(
                                "UPDATE " + OFFERS + " SET status = ? WHERE id = ?")) {
                            update.setString(1, next);
                            update.setString(2, offerId.toString());
                            update.executeUpdate();
                        }
                        connection.commit();
                        return !current.equals(next);
                    }
                } catch (SQLException | RuntimeException exception) {
                    try { connection.rollback(); } catch (SQLException rollback) { exception.addSuppressed(rollback); }
                    throw exception;
                } finally {
                    try { connection.setAutoCommit(true); } catch (SQLException ignored) { }
                }
            } catch (SQLException exception) {
                throw new RestrictedOfferPersistenceException("Could not change restricted offer status.", exception);
            }
        }, executor);
    }

    public record PurchaseResult(String status, Integer serialNumber, BigDecimal balance) { }
}
