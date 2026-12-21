package ru.minepolis.client.gui;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import ru.minepolis.common.cosmetics.AccessoryType;

/** Shared 3D item-model proxies used by the shop preview and in-world renderer. */
public final class CosmeticPreviewItems {
    private CosmeticPreviewItems() { }

    public static ItemStack iconFor(AccessoryType type) {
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
        return new ItemStack(item);
    }
}
