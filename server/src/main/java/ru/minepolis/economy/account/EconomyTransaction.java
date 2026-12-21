package ru.minepolis.economy.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Immutable audit entry for one player's side of an economy operation. */
public record EconomyTransaction(
        UUID id,
        UUID operationId,
        UUID playerId,
        UUID counterpartyId,
        UUID actorId,
        String type,
        BigDecimal amount,
        BigDecimal balanceBefore,
        BigDecimal balanceAfter,
        String reason,
        Instant createdAt
) {
    public EconomyTransaction {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(operationId, "operationId");
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(balanceBefore, "balanceBefore");
        Objects.requireNonNull(balanceAfter, "balanceAfter");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(createdAt, "createdAt");

        if (amount.signum() <= 0 || balanceBefore.signum() < 0 || balanceAfter.signum() < 0) {
            throw new IllegalArgumentException("Invalid transaction amounts.");
        }
    }
}
