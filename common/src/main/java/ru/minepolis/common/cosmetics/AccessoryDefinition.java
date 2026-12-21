package ru.minepolis.common.cosmetics;

import java.util.Objects;
import java.util.regex.Pattern;

/** Immutable, platform-independent definition of one cosmetic item. */
public record AccessoryDefinition(
        String id,
        String displayName,
        AccessoryRarity rarity,
        AccessoryType type
) {
    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_]{2,48}");

    public AccessoryDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(rarity, "rarity");
        Objects.requireNonNull(type, "type");

        if (!ID_PATTERN.matcher(id).matches()) {
            throw new IllegalArgumentException("Invalid accessory id: " + id);
        }
        if (displayName.isBlank() || displayName.length() > 64) {
            throw new IllegalArgumentException("Invalid accessory display name.");
        }
    }

    public int priceInArcons() {
        return rarity.price();
    }
}
