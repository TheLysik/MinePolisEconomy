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
            new Item("electric_arc", "Электрический контур", "Голубые разряды мягко пробегают вокруг персонажа.", "EPIC", "AURA", "electric_arc", 950),
            new Item("golden_sparks", "Золотые искры", "Яркие золотые искры поднимаются от ног.", "RARE", "PARTICLES", "golden_sparks", 520),
            new Item("starfall", "Звёздный след", "Золотистые искры мягко осыпаются за спиной.", "LEGENDARY", "AURA", "starfall", 1600),
            new Item("phoenix_crown", "Корона феникса", "Золотое огненное кольцо с парящими перьями.", "LEGENDARY", "PARTICLES", "phoenix_crown", 2200),
            new Item("rune_circle", "Древние руны", "Светящиеся руны медленно вращаются вокруг игрока.", "LEGENDARY", "AURA", "rune_circle", 2600),
            new Item("moon_orbit", "Лунная орбита", "Серебряные осколки вращаются вокруг игрока.", "COMMON", "AURA", "moon_orbit", 180),
            new Item("cherry_leaf", "Лепестки весны", "Небольшие вишнёвые листья кружатся у ног.", "COMMON", "SPIRAL", "cherry_leaf", 90),
            new Item("ice_shards", "Ледяные осколки", "Маленькие ледяные кристаллы парят над плечами.", "EPIC", "AURA", "ice_shards", 1150),
            new Item("ember_trail", "Угольный след", "Тёплые искры вспыхивают и гаснут за шагами.", "RARE", "PARTICLES", "ember_trail", 460),
            new Item("stardust_trail", "Звёздная пыль", "Мелкие звёзды оставляют мерцающий след при движении.", "LEGENDARY", "PARTICLES", "stardust_trail", 1850)
    );

    public static List<Item> all() { return ITEMS; }
    public static Item find(String id) {
        if (id == null) return null;
        return ITEMS.stream().filter(item -> item.id().equals(id)).findFirst().orElse(null);
    }
}
