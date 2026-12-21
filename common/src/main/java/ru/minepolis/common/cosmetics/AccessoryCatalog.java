package ru.minepolis.common.cosmetics;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Canonical cosmetics catalog shared by the Paper plugin and NeoForge client.
 *
 * The catalog contains metadata only. It deliberately does not create entities,
 * particles, scheduled tasks, or renderer instances.
 */
public final class AccessoryCatalog {
    private static final List<AccessoryDefinition> ITEMS = List.of(
            // Common — 18
            item("soft_aura", "Мягкая аура", AccessoryRarity.COMMON, AccessoryType.AURA),
            item("little_cloud", "Облачко", AccessoryRarity.COMMON, AccessoryType.HEAD),
            item("fireflies", "Светлячки", AccessoryRarity.COMMON, AccessoryType.PARTICLE_EFFECT),
            item("butterfly", "Бабочка", AccessoryRarity.COMMON, AccessoryType.PET),
            item("glowing_eyes", "Сияющие глаза", AccessoryRarity.COMMON, AccessoryType.HEAD),
            item("music_notes", "Музыкальные ноты", AccessoryRarity.COMMON, AccessoryType.PARTICLE_EFFECT),
            item("golden_sparks", "Золотые искры", AccessoryRarity.COMMON, AccessoryType.PARTICLE_EFFECT),
            item("mini_halo", "Мини-нимб", AccessoryRarity.COMMON, AccessoryType.HEAD),
            item("pink_petals", "Розовые лепестки", AccessoryRarity.COMMON, AccessoryType.TRAIL),
            item("tiny_stars", "Звёздочки", AccessoryRarity.COMMON, AccessoryType.ORBITAL),
            item("forest_wreath", "Лесной венок", AccessoryRarity.COMMON, AccessoryType.HEAD),
            item("ice_breath", "Ледяное дыхание", AccessoryRarity.COMMON, AccessoryType.PARTICLE_EFFECT),
            item("fluffy_tail", "Пушистый хвост", AccessoryRarity.COMMON, AccessoryType.BACK),
            item("tiny_mushroom", "Мини-гриб", AccessoryRarity.COMMON, AccessoryType.HEAD),
            item("floating_hearts", "Парящие сердечки", AccessoryRarity.COMMON, AccessoryType.ORBITAL),
            item("pollen", "Пыльца", AccessoryRarity.COMMON, AccessoryType.PARTICLE_EFFECT),
            item("small_backpack", "Маленький рюкзак", AccessoryRarity.COMMON, AccessoryType.BACK),
            item("glowing_bracelet", "Светящийся браслет", AccessoryRarity.COMMON, AccessoryType.HAND),

            // Rare — 20
            item("cherry_spiral", "Вишнёвая спираль", AccessoryRarity.RARE, AccessoryType.PARTICLE_EFFECT),
            item("star_trail", "Звёздный след", AccessoryRarity.RARE, AccessoryType.TRAIL),
            item("bee_companion", "Пчёлка", AccessoryRarity.RARE, AccessoryType.PET),
            item("butterfly_wings", "Крылья бабочки", AccessoryRarity.RARE, AccessoryType.BACK),
            item("ice_aura", "Ледяная аура", AccessoryRarity.RARE, AccessoryType.AURA),
            item("baby_dragon", "Дракончик", AccessoryRarity.RARE, AccessoryType.PET),
            item("magic_staff", "Магический посох", AccessoryRarity.RARE, AccessoryType.BACK),
            item("moon_halo", "Лунный нимб", AccessoryRarity.RARE, AccessoryType.HEAD),
            item("flame_trail", "Огненный след", AccessoryRarity.RARE, AccessoryType.TRAIL),
            item("dark_mist", "Тёмная дымка", AccessoryRarity.RARE, AccessoryType.AURA),
            item("axolotl_companion", "Мини-аксолотль", AccessoryRarity.RARE, AccessoryType.PET),
            item("flying_lantern", "Летающий фонарик", AccessoryRarity.RARE, AccessoryType.PET),
            item("pink_crown", "Розовая корона", AccessoryRarity.RARE, AccessoryType.HEAD),
            item("floating_runes", "Вращающиеся руны", AccessoryRarity.RARE, AccessoryType.ORBITAL),
            item("snowstorm", "Снежная буря", AccessoryRarity.RARE, AccessoryType.PARTICLE_EFFECT),
            item("little_ghost", "Маленький призрак", AccessoryRarity.RARE, AccessoryType.PET),
            item("electric_effect", "Электрический эффект", AccessoryRarity.RARE, AccessoryType.PARTICLE_EFFECT),
            item("autumn_leaves", "Листья осени", AccessoryRarity.RARE, AccessoryType.TRAIL),
            item("golden_chain", "Золотая цепочка", AccessoryRarity.RARE, AccessoryType.BACK),
            item("bat_companion", "Питомец-летучая мышь", AccessoryRarity.RARE, AccessoryType.PET),

            // Epic — 18
            item("particle_crown", "Корона из частиц", AccessoryRarity.EPIC, AccessoryType.HEAD),
            item("magic_wings", "Крылья магии", AccessoryRarity.EPIC, AccessoryType.BACK),
            item("phoenix_companion", "Феникс", AccessoryRarity.EPIC, AccessoryType.PET),
            item("dark_energy", "Тёмная энергия", AccessoryRarity.EPIC, AccessoryType.AURA),
            item("angel_halo", "Ангельский нимб", AccessoryRarity.EPIC, AccessoryType.HEAD),
            item("ender_dragonling", "Эндер-дракончик", AccessoryRarity.EPIC, AccessoryType.PET),
            item("cosmic_orbit", "Космическая орбита", AccessoryRarity.EPIC, AccessoryType.ORBITAL),
            item("fire_soul", "Душа огня", AccessoryRarity.EPIC, AccessoryType.AURA),
            item("crystal_wings", "Кристаллические крылья", AccessoryRarity.EPIC, AccessoryType.BACK),
            item("demon_horns", "Демонические рога", AccessoryRarity.EPIC, AccessoryType.HEAD),
            item("ice_crown", "Ледяная корона", AccessoryRarity.EPIC, AccessoryType.HEAD),
            item("magic_shield", "Магический щит", AccessoryRarity.EPIC, AccessoryType.BACK),
            item("star_cloak", "Звёздный плащ", AccessoryRarity.EPIC, AccessoryType.BACK),
            item("forest_spirit", "Дух леса", AccessoryRarity.EPIC, AccessoryType.PET),
            item("electric_wings", "Электрические крылья", AccessoryRarity.EPIC, AccessoryType.BACK),
            item("cursed_aura", "Проклятая аура", AccessoryRarity.EPIC, AccessoryType.AURA),
            item("golden_phoenix", "Золотой феникс", AccessoryRarity.EPIC, AccessoryType.PET),
            item("sun_crown", "Солнечная корона", AccessoryRarity.EPIC, AccessoryType.HEAD),

            // Legendary — 14
            item("heaven_wings", "Крылья небес", AccessoryRarity.LEGENDARY, AccessoryType.BACK),
            item("royal_crown", "Королевская корона", AccessoryRarity.LEGENDARY, AccessoryType.HEAD),
            item("cosmos_lord", "Владыка космоса", AccessoryRarity.LEGENDARY, AccessoryType.AURA),
            item("great_phoenix", "Великий феникс", AccessoryRarity.LEGENDARY, AccessoryType.PET),
            item("dragon_wings", "Крылья дракона", AccessoryRarity.LEGENDARY, AccessoryType.BACK),
            item("reaper_aura", "Аура жнеца", AccessoryRarity.LEGENDARY, AccessoryType.AURA),
            item("time_guardian", "Хранитель времени", AccessoryRarity.LEGENDARY, AccessoryType.ORBITAL),
            item("ancient_dragon", "Древний дракон", AccessoryRarity.LEGENDARY, AccessoryType.PET),
            item("constellation_crown", "Корона созвездий", AccessoryRarity.LEGENDARY, AccessoryType.HEAD),
            item("divine_radiance", "Божественное сияние", AccessoryRarity.LEGENDARY, AccessoryType.AURA),
            item("ender_spirit", "Дух Эндермира", AccessoryRarity.LEGENDARY, AccessoryType.PET),
            item("time_wings", "Крылья времени", AccessoryRarity.LEGENDARY, AccessoryType.BACK),
            item("star_heart", "Сердце звезды", AccessoryRarity.LEGENDARY, AccessoryType.ORBITAL),
            item("elemental_avatar", "Аватар стихий", AccessoryRarity.LEGENDARY, AccessoryType.AURA)
    );

    private static final Map<String, AccessoryDefinition> BY_ID;

    static {
        Map<String, AccessoryDefinition> index = new LinkedHashMap<>();
        for (AccessoryDefinition definition : ITEMS) {
            if (index.putIfAbsent(definition.id(), definition) != null) {
                throw new ExceptionInInitializerError("Duplicate accessory id: " + definition.id());
            }
        }
        BY_ID = Collections.unmodifiableMap(index);
    }

    private AccessoryCatalog() { }

    private static AccessoryDefinition item(
            String id, String name, AccessoryRarity rarity, AccessoryType type
    ) {
        return new AccessoryDefinition(id, name, rarity, type);
    }

    public static List<AccessoryDefinition> all() {
        return ITEMS;
    }

    public static Optional<AccessoryDefinition> find(String id) {
        if (id == null) return Optional.empty();
        return Optional.ofNullable(BY_ID.get(id));
    }

    public static boolean contains(String id) {
        return id != null && BY_ID.containsKey(id);
    }

    public static int size() {
        return ITEMS.size();
    }
}
