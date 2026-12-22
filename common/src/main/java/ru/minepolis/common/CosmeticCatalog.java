package ru.minepolis.common;

import java.util.List;

/** Stable server/client cosmetic catalogue. Prices are charged in Arcons. */
public final class CosmeticCatalog {
    private CosmeticCatalog() { }

    public record Item(String id, String name, String description, String rarity,
                       String type, String model, int price) { }

    private static final List<Item> ITEMS = List.of(
            new Item("halo_snow", "Снежный нимб", "Тонкое кольцо белых мерцающих частиц над головой.", "COMMON", "PARTICLES", "halo_snow", 120),
            new Item("cherry_leaf", "Лепестки весны", "Небольшие вишнёвые листья кружатся у ног.", "COMMON", "SPIRAL", "cherry_leaf", 90),
            new Item("moon_orbit", "Лунная орбита", "Серебряные осколки плавно движутся вокруг игрока.", "COMMON", "AURA", "moon_orbit", 180),
            new Item("cherry_drift", "Вишнёвый вихрь", "Лепестки сакуры медленно поднимаются по спирали.", "RARE", "SPIRAL", "cherry_spiral", 280),
            new Item("aura_mint", "Мятное сияние", "Мягкая орбита светящихся частиц вокруг персонажа.", "RARE", "AURA", "mint_aura", 320),
            new Item("electric_arc", "Электрическая дуга", "Короткие голубые разряды пробегают вокруг персонажа.", "RARE", "PARTICLES", "electric_arc", 440),
            new Item("golden_sparks", "Золотые искры", "Тёплые золотые искры вспыхивают у плеч и рук.", "RARE", "PARTICLES", "golden_sparks", 490),
            new Item("rune_circle", "Круг рун", "Светящиеся руны вращаются у ног владельца.", "EPIC", "AURA", "rune_circle", 720),
            new Item("cherry_blossom", "Цветение сакуры", "Плотная спираль из розовых и белых лепестков.", "EPIC", "SPIRAL", "cherry_blossom", 780),
            new Item("ice_shards", "Ледяные осколки", "Холодные кристаллы вспыхивают вокруг силуэта.", "EPIC", "PARTICLES", "ice_shards", 920),
            new Item("ember_trail", "Угольный след", "Тёмный пепел и языки синего пламени тянутся за игроком.", "EPIC", "PARTICLES", "ember_trail", 1080),
            new Item("starfall", "Звёздный след", "Золотистые искры мягко осыпаются за спиной.", "LEGENDARY", "AURA", "starfall", 1600),
            new Item("phoenix_crown", "Корона феникса", "Огненное кольцо с редкими вспышками золотого света.", "LEGENDARY", "PARTICLES", "phoenix_crown", 2200),
            new Item("starlight", "Звёздная пыль", "Светящиеся звёзды оставляют за персонажем тонкий след.", "LEGENDARY", "PARTICLES", "starlight", 2450)
    );

    public static List<Item> all() { return ITEMS; }

    public static Item find(String id) {
        if (id == null) return null;
        return ITEMS.stream().filter(item -> item.id().equals(id)).findFirst().orElse(null);
    }
}
