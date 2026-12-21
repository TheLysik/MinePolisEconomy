package ru.minepolis.client.cosmetics;

import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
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

        if (definition.type() == AccessoryType.AURA
                || definition.type() == AccessoryType.PARTICLE_EFFECT
                || definition.type() == AccessoryType.ORBITAL
                || definition.type() == AccessoryType.TRAIL) {
            renderAnimatedEffect(event, definition.type());
        } else {
            ItemStack model = CosmeticPreviewItems.iconFor(definition);
            var pose = event.getPoseStack();
            pose.pushPose();
            switch (definition.type()) {
                case HEAD -> pose.translate(0.0D, 1.72D, 0.0D);
                case BACK -> pose.translate(0.0D, 1.02D, 0.28D);
                case PET -> pose.translate(0.34D, 1.34D, 0.0D);
                case HAND -> pose.translate(0.38D, 1.02D, 0.0D);
                case ORBITAL, AURA, PARTICLE_EFFECT, TRAIL -> { }
            }
            float scale = definition.type() == AccessoryType.BACK ? 0.55F : 0.34F;
            pose.scale(scale, scale, scale);
            minecraft.getItemRenderer().renderStatic(
                    model, ItemDisplayContext.GROUND, event.getPackedLight(), OverlayTexture.NO_OVERLAY,
                    pose, event.getMultiBufferSource(), minecraft.level, 0);
            pose.popPose();
        }
        renderedThisFrame++;
    }

    /**
     * Procedural, animated aura/orbit/trail geometry. These effect categories never
     * render a vanilla item icon: they use layered elliptical ribbons and moving sparks.
     */
    private static void renderAnimatedEffect(RenderPlayerEvent.Post event, AccessoryType type) {
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        PoseStack.Pose pose = poseStack.last();
        VertexConsumer lines = event.getMultiBufferSource().getBuffer(RenderType.lines());
        float time = (net.minecraft.Util.getMillis() % 60000L) / 1000.0F;
        int layers = type == AccessoryType.AURA ? 3 : 2;
        int segments = 48;

        for (int layer = 0; layer < layers; layer++) {
            float radius = 0.38F + layer * 0.13F;
            float baseY = 0.12F + layer * 0.42F;
            float direction = (layer % 2 == 0) ? 1.0F : -0.72F;
            float phase = time * direction * (type == AccessoryType.TRAIL ? 1.8F : 1.1F)
                    + layer * 1.7F;

            for (int i = 0; i < segments; i++) {
                float a0 = (float) (Math.PI * 2.0D * i / segments) + phase;
                float a1 = (float) (Math.PI * 2.0D * (i + 1) / segments) + phase;
                float yWave0 = (float) Math.sin(a0 * 2.0F + time * 1.6F) * 0.045F;
                float yWave1 = (float) Math.sin(a1 * 2.0F + time * 1.6F) * 0.045F;
                float x0 = (float) Math.cos(a0) * radius;
                float z0 = (float) Math.sin(a0) * radius;
                float x1 = (float) Math.cos(a1) * radius;
                float z1 = (float) Math.sin(a1) * radius;
                int alpha = Math.max(70, 205 - layer * 48);

                lines.addVertex(pose, x0, baseY + yWave0, z0)
                        .setColor(238, 238, 248, alpha).setNormal(pose, 0.0F, 1.0F, 0.0F);
                lines.addVertex(pose, x1, baseY + yWave1, z1)
                        .setColor(238, 238, 248, alpha).setNormal(pose, 0.0F, 1.0F, 0.0F);
            }
        }

        // Six orbiting sparks make the effect visibly move instead of reading as a static ring.
        for (int i = 0; i < 6; i++) {
            float angle = time * (i % 2 == 0 ? 1.35F : -0.9F) + (float) (Math.PI * 2.0D * i / 6.0D);
            float radius = 0.48F + (i % 3) * 0.10F;
            float x = (float) Math.cos(angle) * radius;
            float z = (float) Math.sin(angle) * radius;
            float y = 0.22F + (i % 3) * 0.48F
                    + (float) Math.sin(time * 2.0F + i) * 0.08F;
            float size = 0.035F;

            addLine(lines, pose, x - size, y, z, x + size, y, z);
            addLine(lines, pose, x, y - size, z, x, y + size, z);
            addLine(lines, pose, x, y, z - size, x, y, z + size);
        }
        poseStack.popPose();
    }

    private static void addLine(VertexConsumer lines, PoseStack.Pose pose,
                                float x0, float y0, float z0,
                                float x1, float y1, float z1) {
        lines.addVertex(pose, x0, y0, z0).setColor(255, 255, 255, 230)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
        lines.addVertex(pose, x1, y1, z1).setColor(255, 255, 255, 230)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    /** Called after the entity pass; resets the strict per-frame render budget. */
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            renderedThisFrame = 0;
        }
    }
}
