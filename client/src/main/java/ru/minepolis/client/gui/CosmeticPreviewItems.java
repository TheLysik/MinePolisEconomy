package ru.minepolis.client.gui;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import ru.minepolis.common.cosmetics.AccessoryType;
import ru.minepolis.common.cosmetics.AccessoryDefinition;

/** Shared 3D item-model proxies used by the shop preview and in-world renderer. */
public final class CosmeticPreviewItems {
    private CosmeticPreviewItems() { }

    /** Uses a distinct built-in 3D item model for each catalog entry as a preview proxy. */
    public static ItemStack iconFor(AccessoryDefinition definition) {
        Item item = switch (definition.id()) {
            case "soft_aura" -> Items.AMETHYST_SHARD;
            case "little_cloud" -> Items.WHITE_WOOL;
            case "fireflies" -> Items.GLOW_INK_SAC;
            case "butterfly" -> Items.ALLAY_SPAWN_EGG;
            case "glowing_eyes" -> Items.ENDER_EYE;
            case "music_notes" -> Items.NOTE_BLOCK;
            case "golden_sparks" -> Items.GOLD_NUGGET;
            case "mini_halo" -> Items.GOLDEN_CARROT;
            case "pink_petals" -> Items.CHERRY_LEAVES;
            case "tiny_stars" -> Items.NETHER_STAR;
            case "forest_wreath" -> Items.OAK_LEAVES;
            case "ice_breath" -> Items.SNOWBALL;
            case "fluffy_tail" -> Items.RABBIT_HIDE;
            case "tiny_mushroom" -> Items.RED_MUSHROOM;
            case "floating_hearts" -> Items.POPPY;
            case "pollen" -> Items.HONEYCOMB;
            case "small_backpack" -> Items.CHEST;
            case "glowing_bracelet" -> Items.GOLD_INGOT;
            case "cherry_spiral" -> Items.PINK_PETALS;
            case "star_trail" -> Items.FIREWORK_STAR;
            case "bee_companion" -> Items.BEE_SPAWN_EGG;
            case "butterfly_wings" -> Items.PHANTOM_MEMBRANE;
            case "ice_aura" -> Items.PACKED_ICE;
            case "baby_dragon" -> Items.DRAGON_EGG;
            case "magic_staff" -> Items.BLAZE_ROD;
            case "moon_halo" -> Items.CLOCK;
            case "flame_trail" -> Items.BLAZE_POWDER;
            case "dark_mist" -> Items.WITHER_ROSE;
            case "axolotl_companion" -> Items.AXOLOTL_SPAWN_EGG;
            case "flying_lantern" -> Items.LANTERN;
            case "pink_crown" -> Items.PINK_TULIP;
            case "floating_runes" -> Items.ENCHANTED_BOOK;
            case "snowstorm" -> Items.SNOW_BLOCK;
            case "little_ghost" -> Items.GHAST_TEAR;
            case "electric_effect" -> Items.LIGHTNING_ROD;
            case "autumn_leaves" -> Items.ACACIA_LEAVES;
            case "golden_chain" -> Items.CHAIN;
            case "bat_companion" -> Items.BAT_SPAWN_EGG;
            case "particle_crown" -> Items.GOLDEN_HELMET;
            case "magic_wings" -> Items.ELYTRA;
            case "phoenix_companion" -> Items.BLAZE_SPAWN_EGG;
            case "dark_energy" -> Items.ENDER_PEARL;
            case "angel_halo" -> Items.GLOWSTONE;
            case "ender_dragonling" -> Items.END_CRYSTAL;
            case "cosmic_orbit" -> Items.SPYGLASS;
            case "fire_soul" -> Items.MAGMA_CREAM;
            case "crystal_wings" -> Items.AMETHYST_CLUSTER;
            case "demon_horns" -> Items.GOAT_HORN;
            case "ice_crown" -> Items.BLUE_ICE;
            case "magic_shield" -> Items.SHIELD;
            case "star_cloak" -> Items.BLACK_BANNER;
            case "forest_spirit" -> Items.MOSS_BLOCK;
            case "electric_wings" -> Items.TRIDENT;
            case "cursed_aura" -> Items.WITHER_SKELETON_SKULL;
            case "golden_phoenix" -> Items.GOLDEN_APPLE;
            case "sun_crown" -> Items.SUNFLOWER;
            case "heaven_wings" -> Items.ELYTRA;
            case "royal_crown" -> Items.DIAMOND_HELMET;
            case "cosmos_lord" -> Items.END_ROD;
            case "great_phoenix" -> Items.PHOENIX_SPAWN_EGG;
            case "dragon_wings" -> Items.DRAGON_HEAD;
            case "reaper_aura" -> Items.NETHERITE_HOE;
            case "time_guardian" -> Items.CLOCK;
            case "ancient_dragon" -> Items.DRAGON_EGG;
            case "constellation_crown" -> Items.END_CRYSTAL;
            case "divine_radiance" -> Items.BEACON;
            case "ender_spirit" -> Items.ENDERMAN_SPAWN_EGG;
            case "time_wings" -> Items.ELYTRA;
            case "star_heart" -> Items.HEART_OF_THE_SEA;
            case "elemental_avatar" -> Items.TOTEM_OF_UNDYING;
            default -> fallback(definition.type());
        };
        return new ItemStack(item);
    }

    public static ItemStack iconFor(AccessoryType type) {
        return new ItemStack(fallback(type));
    }

    private static Item fallback(AccessoryType type) {
        Item item = switch (type) {
            case AURA -> Items.AMETHYST_SHARD;
            case PARTICLE_EFFECT -> Items.GLOWSTONE_DUST;
            case HEAD -> Items.GOLDEN_HELMET;
            case BACK -> Items.ELYTRA;
            case PET -> Items.ALLAY_SPAWN_EGG;
            case TRAIL -> Items.FIREWORK_ROCKET;
            case HAND -> Items.TOTEM_OF_UNDYING;
            case ORBITAL -> Items.END_CRYSTAL;
        };
        return item;
    }
}
