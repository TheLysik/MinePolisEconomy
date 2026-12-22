package ru.minepolis.economy.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** A player-created job with its reward held in escrow until completion. */
public record EconomyContract(
        UUID id,
        UUID creatorId,
        UUID workerId,
        String title,
        String description,
        BigDecimal reward,
        Status status,
        Instant createdAt,
        Instant updatedAt,
        Instant acceptedAt,
        Instant submittedAt,
        Instant completedAt
) {
    public EconomyContract {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(creatorId, "creatorId");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(reward, "reward");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(updatedAt, "updatedAt");
        if (title.isBlank() || title.length() > 80) {
            throw new IllegalArgumentException("Contract title must contain 1–80 characters.");
        }
        if (description.isBlank() || description.length() > 500) {
            throw new IllegalArgumentException("Contract description must contain 1–500 characters.");
        }
        if (reward.signum() <= 0) {
            throw new IllegalArgumentException("Contract reward must be positive.");
        }
        if (status == Status.OPEN && workerId != null) {
            throw new IllegalArgumentException("An open contract cannot have a worker.");
        }
        if ((status == Status.ACCEPTED || status == Status.SUBMITTED || status == Status.COMPLETED)
                && workerId == null) {
            throw new IllegalArgumentException("An active contract must have a worker.");
        }
    }

    public enum Status {
        OPEN,
        ACCEPTED,
        SUBMITTED,
        COMPLETED,
        CANCELLED
    }
}
