package ru.minepolis.common;

import java.util.List;

/** Stable server/client cosmetic catalogue. Prices are charged in Arcons. */
public final class CosmeticCatalog {
    private CosmeticCatalog() { }

    public record Item(String id, String name, String description, String rarity,
                       String type, String model, int price) { }

    private static final List<Item> ITEMS = List.of(
            new Item("halo_snow", "Снежный нимб", "Тонкое кольцо белых мерцающих частиц над головой.", "COMMON", "PARTICLES", "halo_snow", 120),
            new Item("cherry_drift", "Вишнёвый вихрь", "Лепестки сакуры медленно поднимаются по спирали.", "RARE", "SPIRAL", "cherry_spiral", 280),
            new Item("aura_mint", "Мятное сияние", "Мягкая орбита светящихся частиц вокруг персонажа.", "RARE", "AURA", "mint_aura", 320),
            new Item("halo_celestial", "Небесная корона", "Двойной нимб с редкими звёздными вспышками.", "EPIC", "PARTICLES", "celestial_halo", 650),
            new Item("cherry_blossom", "Цветение сакуры", "Плотная спираль из розовых и белых лепестков.", "EPIC", "SPIRAL", "cherry_blossom", 780),
            new Item("fox_companion", "Лисёнок-компаньон", "Маленькая лиса держится рядом с владельцем.", "EPIC", "PET", "fox_companion", 950),
            new Item("cat_companion", "Котёнок-компаньон", "Любопытный кот следует за хозяином.", "RARE", "PET", "cat_companion", 520),
            new Item("starfall", "Звёздный след", "Золотистые искры мягко осыпаются за спиной.", "LEGENDARY", "AURA", "starfall", 1600),
            new Item("phoenix_crown", "Корона феникса", "Золотое огненное кольцо с парящими перьями.", "LEGENDARY", "PARTICLES", "phoenix_crown", 2200),
            new Item("spirit_fox", "Дух лисы", "Призрачный лисёнок с переливающимся хвостом.", "LEGENDARY", "PET", "spirit_fox", 2600),
            new Item("moon_orbit", "Лунная орбита", "Серебряные осколки вращаются вокруг игрока.", "COMMON", "AURA", "moon_orbit", 180),
            new Item("cherry_leaf", "Лепестки весны", "Небольшие вишнёвые листья кружатся у ног.", "COMMON", "SPIRAL", "cherry_leaf", 90)
    );

    public static List<Item> all() { return ITEMS; }
    public static Item find(String id) {
        if (id == null) return null;
        return ITEMS.stream().filter(item -> item.id().equals(id)).findFirst().orElse(null);
    }
}
