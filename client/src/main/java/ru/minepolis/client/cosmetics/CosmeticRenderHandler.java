package ru.minepolis.client.cosmetics;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import ru.minepolis.client.gui.CosmeticPreviewItems;
import ru.minepolis.client.network.CosmeticsClientState;
import ru.minepolis.common.cosmetics.AccessoryCatalog;
import ru.minepolis.common.cosmetics.AccessoryDefinition;
import ru.minepolis.common.cosmetics.AccessoryType;

/**
 * Renders one lightweight 3D accessory proxy for nearby players.
 * No entities, particles, per-player tick tasks, or network polling are created.
 */
public final class CosmeticRenderHandler {
    private static final double MAX_RENDER_DISTANCE_SQUARED = 64.0 * 64.0;
    private static final int MAX_ACCESSORIES_PER_FRAME = 24;
    private static int renderedThisFrame;

    private CosmeticRenderHandler() { }

    public static void onRenderPlayer(RenderPlayerEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        Player localPlayer = minecraft.player;
        if (!CosmeticsClientState.visible()) return;
        Player renderedPlayer = event.getEntity();
        if (localPlayer == null || minecraft.level == null) return;
        if (localPlayer.distanceToSqr(renderedPlayer) > MAX_RENDER_DISTANCE_SQUARED) return;
        if (renderedThisFrame >= MAX_ACCESSORIES_PER_FRAME) return;

        String accessoryId = CosmeticsClientState.equippedFor(renderedPlayer.getUUID());
        if (accessoryId == null) return;
        AccessoryDefinition definition = AccessoryCatalog.find(accessoryId).orElse(null);
        if (definition == null) return;

        ItemStack model = CosmeticPreviewItems.iconFor(definition.type());
        var pose = event.getPoseStack();
        pose.pushPose();
        switch (definition.type()) {
            case HEAD -> pose.translate(0.0D, 1.72D, 0.0D);
            case BACK -> pose.translate(0.0D, 1.02D, 0.28D);
            case PET -> pose.translate(0.34D, 1.34D, 0.0D);
            case HAND -> pose.translate(0.38D, 1.02D, 0.0D);
            case ORBITAL -> pose.translate(0.0D, 1.28D, 0.22D);
            case AURA, PARTICLE_EFFECT -> pose.translate(0.0D, 0.92D, 0.0D);
            case TRAIL -> pose.translate(0.0D, 0.18D, 0.0D);
        }
        float scale = definition.type() == AccessoryType.BACK ? 0.55F : 0.34F;
        pose.scale(scale, scale, scale);
        minecraft.getItemRenderer().renderStatic(
                model, ItemDisplayContext.GROUND, event.getPackedLight(), OverlayTexture.NO_OVERLAY,
                pose, event.getMultiBufferSource(), minecraft.level, 0);
        pose.popPose();
        renderedThisFrame++;
    }

    /** Called after the entity pass; resets the strict per-frame render budget. */
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            renderedThisFrame = 0;
        }
    }
}
