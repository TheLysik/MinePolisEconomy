package ru.minepolis.economy.account;

import ru.minepolis.common.CosmeticCatalog;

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

/** Fixed-supply offers. A successful purchase grants the same cosmetic ownership used by the regular shop. */
public final class RestrictedOfferService {
    private static final String OFFERS = "minepolis_restricted_offers";
    private static final String OWNERSHIP = "minepolis_restricted_offer_ownership";
    private static final BigDecimal MAX_PRICE = new BigDecimal("999999999999999.9999");

    private final DataSource dataSource;
    private final Executor databaseExecutor;

    public RestrictedOfferService(DataSource dataSource, Executor databaseExecutor) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.databaseExecutor = Objects.requireNonNull(databaseExecutor, "databaseExecutor");
    }

    public CompletionStage<Void> initializeSchema() {
        return CompletableFuture.runAsync(() -> {
            try (Connection connection = dataSource.getConnection();
                 Statement statement = connection.createStatement()) {
                statement.execute("""
                    CREATE TABLE IF NOT EXISTS minepolis_restricted_offers (
                        id CHAR(36) NOT NULL,
                        cosmetic_id VARCHAR(32) NOT NULL,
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
                        UNIQUE KEY uq_minepolis_restricted_cosmetic (cosmetic_id),
                        INDEX idx_minepolis_restricted_status (status, created_at),
                        CONSTRAINT chk_minepolis_restricted_price CHECK (price > 0),
                        CONSTRAINT chk_minepolis_restricted_supply CHECK
                            (total_supply > 0 AND sold_count >= 0 AND sold_count <= total_supply)
                    ) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
                statement.execute("""
                    CREATE TABLE IF NOT EXISTS minepolis_restricted_offer_admin_log (
                        id BIGINT NOT NULL AUTO_INCREMENT,
                        offer_id CHAR(36) NOT NULL,
                        actor VARCHAR(64) NOT NULL,
                        action VARCHAR(16) NOT NULL,
                        previous_status VARCHAR(16) NULL,
                        new_status VARCHAR(16) NOT NULL,
                        created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        PRIMARY KEY (id),
                        INDEX idx_minepolis_restricted_admin_offer (offer_id, created_at)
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
                        UNIQUE KEY uq_minepolis_restricted_owner (offer_id, player_uuid),
                        UNIQUE KEY uq_minepolis_restricted_serial (offer_id, serial_number),
                        UNIQUE KEY uq_minepolis_restricted_operation (purchase_operation_id),
                        INDEX idx_minepolis_restricted_player (player_uuid, purchased_at),
                        CONSTRAINT fk_minepolis_restricted_offer FOREIGN KEY (offer_id)
                            REFERENCES minepolis_restricted_offers(id)
                    ) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
            } catch (SQLException exception) {
                throw new RestrictedOfferPersistenceException("Could not initialize restricted offers.", exception);
            }
        }, databaseExecutor);
    }

    public CompletionStage<List<OfferEntry>> findOffers(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        return CompletableFuture.supplyAsync(() -> {
            String sql = """
                SELECT o.id, o.cosmetic_id, o.title, o.description, o.rarity, o.price,
                       o.total_supply, o.sold_count, o.status, own.serial_number,
                       co.cosmetic_id IS NOT NULL AS cosmetic_owned
                FROM minepolis_restricted_offers o
                LEFT JOIN minepolis_restricted_offer_ownership own
                  ON own.offer_id = o.id AND own.player_uuid = ?
                LEFT JOIN minepolis_cosmetic_owned co
                  ON co.player_uuid = ? AND co.cosmetic_id = o.cosmetic_id
                WHERE o.status <> 'ARCHIVED'
                ORDER BY CASE o.status WHEN 'ACTIVE' THEN 0 WHEN 'SOLD_OUT' THEN 1 ELSE 2 END,
                         o.created_at DESC
                LIMIT 20
                """;
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, playerId.toString());
                statement.setString(2, playerId.toString());
                try (ResultSet rs = statement.executeQuery()) {
                    List<OfferEntry> entries = new ArrayList<>();
                    while (rs.next()) {
                        int serial = rs.getInt("serial_number");
                        Integer ownedSerial = rs.wasNull() ? null : serial;
                        entries.add(new OfferEntry(UUID.fromString(rs.getString("id")),
                                rs.getString("cosmetic_id"), rs.getString("title"),
                                rs.getString("description"), rs.getString("rarity"),
                                rs.getBigDecimal("price").stripTrailingZeros().toPlainString(),
                                rs.getInt("total_supply"), rs.getInt("sold_count"),
                                rs.getString("status"), rs.getBoolean("cosmetic_owned"), ownedSerial));
                    }
                    return List.copyOf(entries);
                }
            } catch (SQLException exception) {
                throw new RestrictedOfferPersistenceException("Could not load restricted offers.", exception);
            }
        }, databaseExecutor);
    }

    public CompletionStage<List<OfferEntry>> findAllOffers() {
        return CompletableFuture.supplyAsync(() -> {
            String sql = """
                SELECT id, cosmetic_id, title, description, rarity, price,
                       total_supply, sold_count, status
                FROM minepolis_restricted_offers
                ORDER BY created_at DESC LIMIT 100
                """;
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement(sql);
                 ResultSet rs = statement.executeQuery()) {
                List<OfferEntry> entries = new ArrayList<>();
                while (rs.next()) {
                    entries.add(new OfferEntry(UUID.fromString(rs.getString("id")),
                            rs.getString("cosmetic_id"), rs.getString("title"),
                            rs.getString("description"), rs.getString("rarity"),
                            rs.getBigDecimal("price").stripTrailingZeros().toPlainString(),
                            rs.getInt("total_supply"), rs.getInt("sold_count"),
                            rs.getString("status"), false, null));
                }
                return List.copyOf(entries);
            } catch (SQLException exception) {
                throw new RestrictedOfferPersistenceException("Could not load restricted offers.", exception);
            }
        }, databaseExecutor);
    }

    public CompletionStage<PurchaseResult> purchase(UUID playerId, UUID offerId, UUID operationId) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(offerId, "offerId");
        Objects.requireNonNull(operationId, "operationId");
        return CompletableFuture.supplyAsync(
                () -> purchaseBlocking(playerId, offerId, operationId), databaseExecutor);
    }

    private PurchaseResult purchaseBlocking(UUID playerId, UUID offerId, UUID operationId) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                String cosmeticId;
                BigDecimal price;
                int totalSupply;
                int soldCount;
                String status;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT cosmetic_id, price, total_supply, sold_count, status FROM " + OFFERS + " WHERE id = ? FOR UPDATE")) {
                    statement.setString(1, offerId.toString());
                    try (ResultSet rs = statement.executeQuery()) {
                        if (!rs.next()) {
                            connection.rollback();
                            return new PurchaseResult("NOT_FOUND", null, null, null);
                        }
                        cosmeticId = rs.getString("cosmetic_id");
                        price = rs.getBigDecimal("price");
                        totalSupply = rs.getInt("total_supply");
                        soldCount = rs.getInt("sold_count");
                        status = rs.getString("status");
                    }
                }

                Integer existingSerial = findOwnedSerial(connection, offerId, playerId);
                if (existingSerial != null) {
                    connection.rollback();
                    return new PurchaseResult("ALREADY_OWNED", existingSerial, null, null);
                }
                if (!"ACTIVE".equals(status)) {
                    connection.rollback();
                    return new PurchaseResult("SOLD_OUT".equals(status) ? "SOLD_OUT" : "UNAVAILABLE", null, null, null);
                }
                if (soldCount >= totalSupply) {
                    connection.rollback();
                    return new PurchaseResult("SOLD_OUT", null, null, null);
                }

                BigDecimal before;
                java.time.Instant createdAt;
                try (PreparedStatement wallet = connection.prepareStatement(
                        "SELECT balance, created_at FROM minepolis_accounts WHERE player_uuid = ? FOR UPDATE")) {
                    wallet.setString(1, playerId.toString());
                    try (ResultSet rs = wallet.executeQuery()) {
                        if (!rs.next()) {
                            connection.rollback();
                            return new PurchaseResult("ACCOUNT_NOT_FOUND", null, null, null);
                        }
                        before = rs.getBigDecimal("balance");
                        createdAt = rs.getTimestamp("created_at").toInstant();
                    }
                }

                // An item already acquired through the normal shop must not be charged again.
                try (PreparedStatement owned = connection.prepareStatement(
                        "SELECT cosmetic_id FROM minepolis_cosmetic_owned WHERE player_uuid = ? AND cosmetic_id = ? FOR UPDATE")) {
                    owned.setString(1, playerId.toString());
                    owned.setString(2, cosmeticId);
                    try (ResultSet rs = owned.executeQuery()) {
                        if (rs.next()) {
                            connection.rollback();
                            return new PurchaseResult("ALREADY_OWNED", null, before, null);
                        }
                    }
                }
                if (before.compareTo(price) < 0) {
                    connection.rollback();
                    return new PurchaseResult("INSUFFICIENT_FUNDS", null, before, null);
                }

                BigDecimal after = before.subtract(price);
                try (PreparedStatement debit = connection.prepareStatement(
                        "UPDATE minepolis_accounts SET balance = ?, updated_at = CURRENT_TIMESTAMP WHERE player_uuid = ?")) {
                    debit.setBigDecimal(1, after);
                    debit.setString(2, playerId.toString());
                    if (debit.executeUpdate() != 1) throw new SQLException("Wallet debit failed.");
                }

                int serial = soldCount + 1;
                try (PreparedStatement update = connection.prepareStatement(
                        "UPDATE " + OFFERS + " SET sold_count = ?, status = ? WHERE id = ? AND sold_count = ?")) {
                    update.setInt(1, serial);
                    update.setString(2, serial >= totalSupply ? "SOLD_OUT" : "ACTIVE");
                    update.setString(3, offerId.toString());
                    update.setInt(4, soldCount);
                    if (update.executeUpdate() != 1) throw new SQLException("Offer stock changed unexpectedly.");
                }

                // This is the same ownership table read by the existing collection/equip system.
                try (PreparedStatement grant = connection.prepareStatement(
                        "INSERT INTO minepolis_cosmetic_owned(player_uuid, cosmetic_id) VALUES (?, ?)")) {
                    grant.setString(1, playerId.toString());
                    grant.setString(2, cosmeticId);
                    grant.executeUpdate();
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
                    transaction.setString(7, "Покупка ограниченного предложения: " + cosmeticId);
                    transaction.executeUpdate();
                }

                java.time.Instant updatedAt;
                try (PreparedStatement query = connection.prepareStatement(
                        "SELECT updated_at FROM minepolis_accounts WHERE player_uuid = ?")) {
                    query.setString(1, playerId.toString());
                    try (ResultSet rs = query.executeQuery()) {
                        if (!rs.next()) throw new SQLException("Wallet disappeared after purchase.");
                        updatedAt = rs.getTimestamp("updated_at").toInstant();
                    }
                }
                connection.commit();
                return new PurchaseResult("SUCCESS", serial, after,
                        new EconomyAccount(playerId, after, createdAt, updatedAt));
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

    public CompletionStage<UUID> createOffer(String cosmeticId, BigDecimal price, int supply) {
        return createOffer(cosmeticId, price, supply, "SYSTEM");
    }

    public CompletionStage<UUID> createOffer(String cosmeticId, BigDecimal price, int supply, String actor) {
        CosmeticCatalog.Item item = CosmeticCatalog.find(cosmeticId);
        if (item == null) return CompletableFuture.failedFuture(
                new IllegalArgumentException("Unknown cosmetic id."));
        if (price == null || price.signum() <= 0 || price.compareTo(MAX_PRICE) > 0
                || supply < 1 || supply > 1_000_000) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid price or supply."));
        }
        UUID id = UUID.randomUUID();
        String safeActor = sanitizeActor(actor);
        return CompletableFuture.runAsync(() -> {
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try (PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO minepolis_restricted_offers
                        (id, cosmetic_id, title, description, rarity, price, total_supply, sold_count, status)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 0, 'ACTIVE')
                    """)) {
                    statement.setString(1, id.toString());
                    statement.setString(2, item.id());
                    statement.setString(3, item.name());
                    statement.setString(4, item.description());
                    statement.setString(5, item.rarity());
                    statement.setBigDecimal(6, price);
                    statement.setInt(7, supply);
                    statement.executeUpdate();
                    insertAdminLog(connection, id, safeActor, "CREATE", null, "ACTIVE");
                    connection.commit();
                } catch (SQLException | RuntimeException exception) {
                    try { connection.rollback(); } catch (SQLException rollback) { exception.addSuppressed(rollback); }
                    throw exception;
                }
            } catch (SQLException exception) {
                throw new RestrictedOfferPersistenceException("Could not create restricted offer.", exception);
            }
        }, databaseExecutor).thenApply(ignored -> id);
    }

    public CompletionStage<Boolean> changeStatus(UUID offerId, String action) {
        return changeStatus(offerId, action, "SYSTEM");
    }

    public CompletionStage<Boolean> changeStatus(UUID offerId, String action, String actor) {
        Objects.requireNonNull(offerId, "offerId");
        if (!List.of("ENABLE", "DISABLE", "ARCHIVE").contains(action))
            return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid offer action."));
        String safeActor = sanitizeActor(actor);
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
                        if (!current.equals(next)) {
                            try (PreparedStatement update = connection.prepareStatement(
                                    "UPDATE " + OFFERS + " SET status = ? WHERE id = ?")) {
                                update.setString(1, next);
                                update.setString(2, offerId.toString());
                                update.executeUpdate();
                            }
                            insertAdminLog(connection, offerId, safeActor, action, current, next);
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
        }, databaseExecutor);
    }

    private static String sanitizeActor(String actor) {
        if (actor == null || actor.isBlank()) return "SYSTEM";
        return actor.length() <= 64 ? actor : actor.substring(0, 64);
    }

    private static void insertAdminLog(Connection connection, UUID offerId, String actor,
                                        String action, String previousStatus, String newStatus)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO minepolis_restricted_offer_admin_log
                    (offer_id, actor, action, previous_status, new_status)
                VALUES (?, ?, ?, ?, ?)
                """)) {
            statement.setString(1, offerId.toString());
            statement.setString(2, actor);
            statement.setString(3, action);
            statement.setString(4, previousStatus);
            statement.setString(5, newStatus);
            statement.executeUpdate();
        }
    }

    public record OfferEntry(UUID id, String cosmeticId, String title, String description,
                             String rarity, String price, int totalSupply, int soldCount,
                             String status, boolean cosmeticOwned, Integer ownedSerialNumber) { }

    public record PurchaseResult(String status, Integer serialNumber, BigDecimal balance,
                                 EconomyAccount account) { }

    public static final class RestrictedOfferPersistenceException extends RuntimeException {
        public RestrictedOfferPersistenceException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
