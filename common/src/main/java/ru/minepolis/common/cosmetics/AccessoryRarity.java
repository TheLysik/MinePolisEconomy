package ru.minepolis.common.cosmetics;

/** Cosmetic rarity and its base shop price in Arcons. */
public enum AccessoryRarity {
    COMMON(100),
    RARE(350),
    EPIC(900),
    LEGENDARY(2_500);

    private final int price;

    AccessoryRarity(int price) {
        this.price = price;
    }

    public int price() {
        return price;
    }
}
