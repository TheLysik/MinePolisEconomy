package ru.minepolis.common.cosmetics;

import java.util.Objects;
import java.util.Optional;

/**
 * A player's complete cosmetic loadout.
 *
 * This model intentionally contains one field, so equipping a new accessory
 * replaces the previous one instead of creating additional slots.
 */
public final class AccessoryLoadout {
    private final String equippedAccessoryId;

    private AccessoryLoadout(String equippedAccessoryId) {
        this.equippedAccessoryId = equippedAccessoryId;
    }

    public static AccessoryLoadout empty() {
        return new AccessoryLoadout(null);
    }

    public static AccessoryLoadout of(String accessoryId) {
        Objects.requireNonNull(accessoryId, "accessoryId");
        if (!AccessoryCatalog.contains(accessoryId)) {
            throw new IllegalArgumentException("Unknown accessory: " + accessoryId);
        }
        return new AccessoryLoadout(accessoryId);
    }

    public Optional<String> equippedAccessoryId() {
        return Optional.ofNullable(equippedAccessoryId);
    }

    public boolean isEmpty() {
        return equippedAccessoryId == null;
    }

    /** Returns a new loadout with exactly this one accessory equipped. */
    public AccessoryLoadout equip(String accessoryId) {
        return of(accessoryId);
    }

    public AccessoryLoadout unequip() {
        return empty();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof AccessoryLoadout that)) return false;
        return Objects.equals(equippedAccessoryId, that.equippedAccessoryId);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(equippedAccessoryId);
    }

    @Override
    public String toString() {
        return "AccessoryLoadout[equippedAccessoryId=" + equippedAccessoryId + "]";
    }
}
