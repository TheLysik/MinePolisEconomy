package ru.minepolis.client.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import ru.minepolis.client.gui.CosmeticPreviewItems;
import ru.minepolis.client.network.CosmeticsClientState;
import ru.minepolis.common.cosmetics.AccessoryCatalog;
import ru.minepolis.common.cosmetics.AccessoryDefinition;
import ru.minepolis.common.cosmetics.AccessoryType;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Client-only cosmetic renderer. Pets are lightweight, unattached render-only entities:
 * they follow their owner in render space and are never added to the world.
 */
public final class CosmeticRenderHandler {
    private static final double MAX_RENDER_DISTANCE_SQUARED = 64.0 * 64.0;
    private static final int MAX_ACCESSORIES_PER_FRAME = 24;
    private static final int MAX_CACHED_PETS = 64;
    private static int renderedThisFrame;
    private static Level cachedLevel;
    private static final Map<UUID, CachedPet> PET_CACHE = new LinkedHashMap<>(16, 0.75F, true);

    private record CachedPet(String accessoryId, Entity entity) { }

    private CosmeticRenderHandler() { }

    public static void onRenderPlayer(RenderPlayerEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        Player localPlayer = minecraft.player;
        Player renderedPlayer = event.getEntity();
        if (!CosmeticsClientState.visible() || localPlayer == null || minecraft.level == null) return;
        if (localPlayer.distanceToSqr(renderedPlayer) > MAX_RENDER_DISTANCE_SQUARED) return;
        if (renderedThisFrame >= MAX_ACCESSORIES_PER_FRAME) return;

        if (cachedLevel != minecraft.level) {
            PET_CACHE.clear();
            cachedLevel = minecraft.level;
        }

        String accessoryId = CosmeticsClientState.equippedFor(renderedPlayer.getUUID());
        if (accessoryId == null) {
            PET_CACHE.remove(renderedPlayer.getUUID());
            return;
        }
        AccessoryDefinition definition = AccessoryCatalog.find(accessoryId).orElse(null);
        if (definition == null) return;

        if (definition.type() == AccessoryType.PET) {
            renderPetCompanion(event, definition, renderedPlayer);
        } else if (definition.type() == AccessoryType.AURA
                || definition.type() == AccessoryType.PARTICLE_EFFECT
                || definition.type() == AccessoryType.ORBITAL
                || definition.type() == AccessoryType.TRAIL) {
            renderAnimatedEffect(event, definition.type(), definition.id());
        } else {
            renderItemAccessory(event, definition);
        }
        renderedThisFrame++;
    }

    private static void renderItemAccessory(RenderPlayerEvent.Post event, AccessoryDefinition definition) {
        Minecraft minecraft = Minecraft.getInstance();
        ItemStack model = CosmeticPreviewItems.iconFor(definition);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        switch (definition.type()) {
            case HEAD -> pose.translate(0.0D, 1.72D, 0.0D);
            case BACK -> pose.translate(0.0D, 1.02D, 0.28D);
            case HAND -> pose.translate(0.38D, 1.02D, 0.0D);
            case PET, ORBITAL, AURA, PARTICLE_EFFECT, TRAIL -> { }
        }
        float scale = definition.type() == AccessoryType.BACK ? 0.55F : 0.34F;
        pose.scale(scale, scale, scale);
        minecraft.getItemRenderer().renderStatic(
                model, ItemDisplayContext.FIXED, event.getPackedLight(), OverlayTexture.NO_OVERLAY,
                pose, event.getMultiBufferSource(), minecraft.level, 0);
        pose.popPose();
    }

    /**
     * Render a real vanilla mob model next to the owner. The entity is not inserted into
     * Level, cannot collide, pathfind, take damage, or consume server resources.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void renderPetCompanion(RenderPlayerEvent.Post event,
                                           AccessoryDefinition definition, Player owner) {
        Minecraft minecraft = Minecraft.getInstance();
        Entity pet = cachedPet(minecraft.level, owner.getUUID(), definition.id());
        if (pet == null) return;

        pet.tickCount = owner.tickCount;
        pet.setYRot(owner.getYRot());
        pet.yRotO = owner.yRotO;

        float time = (owner.tickCount + event.getPartialTick()) * 0.12F;
        float bob = (float) Math.sin(time) * 0.045F;
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        // Keep the companion at the player's side, slightly behind the shoulder line.
        pose.translate(0.58D, 0.20D + bob, 0.10D);
        pose.scale(0.48F, 0.48F, 0.48F);
        EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
        EntityRenderer renderer = dispatcher.getRenderer(pet);
        renderer.render(pet, owner.getYRot(), event.getPartialTick(),
                pose, event.getMultiBufferSource(), event.getPackedLight());
        pose.popPose();
    }

    private static Entity cachedPet(Level level, UUID ownerId, String accessoryId) {
        CachedPet cached = PET_CACHE.get(ownerId);
        if (cached != null && cached.accessoryId().equals(accessoryId)) return cached.entity();

        EntityType<?> type = petType(accessoryId);
        Entity pet = type.create(level).orElse(null);
        if (pet == null) return null;
        if (pet instanceof Mob mob) {
            mob.setNoAi(true);
            mob.setSilent(true);
            mob.setNoGravity(true);
        }
        if (pet instanceof AgeableMob ageable) ageable.setBaby(true);
        pet.setPos(0.0D, 0.0D, 0.0D);
        PET_CACHE.put(ownerId, new CachedPet(accessoryId, pet));
        while (PET_CACHE.size() > MAX_CACHED_PETS) {
            UUID eldest = PET_CACHE.keySet().iterator().next();
            PET_CACHE.remove(eldest);
        }
        return pet;
    }

    private static EntityType<?> petType(String id) {
        return switch (id) {
            case "bee_companion" -> EntityType.BEE;
            case "axolotl_companion" -> EntityType.AXOLOTL;
            case "bat_companion" -> EntityType.BAT;
            case "little_ghost" -> EntityType.ALLAY;
            case "phoenix_companion", "golden_phoenix", "great_phoenix" -> EntityType.PARROT;
            case "ender_dragonling", "ancient_dragon" -> EntityType.ENDERMITE;
            case "flying_lantern" -> EntityType.ALLAY;
            case "forest_spirit" -> EntityType.FOX;
            case "ender_spirit" -> EntityType.ENDERMAN;
            default -> EntityType.CAT;
        };
    }

    /** Animated local geometry; no particle entities or per-player tasks are spawned. */
    private static void renderAnimatedEffect(RenderPlayerEvent.Post event, AccessoryType type, String id) {
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        PoseStack.Pose pose = poseStack.last();
        VertexConsumer lines = event.getMultiBufferSource().getBuffer(RenderType.lines());
        float time = (net.minecraft.Util.getMillis() % 60000L) / 1000.0F;
        int layers = type == AccessoryType.AURA ? 3 : 2;
        int segments = 48;
        boolean petals = id.contains("petal") || id.contains("cherry") || id.contains("autumn");
        int red = petals ? 255 : id.contains("ice") || id.contains("snow") ? 170 : 238;
        int green = petals ? 166 : id.contains("fire") ? 150 : 220;
        int blue = petals ? 198 : id.contains("fire") ? 90 : 248;

        for (int layer = 0; layer < layers; layer++) {
            float radius = 0.38F + layer * 0.13F;
            float baseY = 0.12F + layer * 0.42F;
            float direction = (layer % 2 == 0) ? 1.0F : -0.72F;
            float phase = time * direction * (type == AccessoryType.TRAIL ? 1.8F : 1.1F)
                    + layer * 1.7F;
            for (int i = 0; i < segments; i++) {
                float a0 = (float) (Math.PI * 2.0D * i / segments) + phase;
                float a1 = (float) (Math.PI * 2.0D * (i + 1) / segments) + phase;
                float wave0 = (float) Math.sin(a0 * 2.0F + time * 1.6F) * 0.045F;
                float wave1 = (float) Math.sin(a1 * 2.0F + time * 1.6F) * 0.045F;
                float x0 = (float) Math.cos(a0) * radius;
                float z0 = (float) Math.sin(a0) * radius;
                float x1 = (float) Math.cos(a1) * radius;
                float z1 = (float) Math.sin(a1) * radius;
                int alpha = Math.max(70, 205 - layer * 48);
                lines.addVertex(pose, x0, baseY + wave0, z0)
                        .setColor(red, green, blue, alpha).setNormal(pose, 0.0F, 1.0F, 0.0F);
                lines.addVertex(pose, x1, baseY + wave1, z1)
                        .setColor(red, green, blue, alpha).setNormal(pose, 0.0F, 1.0F, 0.0F);
            }
        }

        int sparkCount = petals ? 10 : 6;
        for (int i = 0; i < sparkCount; i++) {
            float angle = time * (i % 2 == 0 ? 1.35F : -0.9F)
                    + (float) (Math.PI * 2.0D * i / sparkCount);
            float radius = 0.48F + (i % 3) * 0.10F;
            float x = (float) Math.cos(angle) * radius;
            float z = (float) Math.sin(angle) * radius;
            float y = 0.22F + (i % 3) * 0.48F + (float) Math.sin(time * 2.0F + i) * 0.08F;
            float size = petals ? 0.025F : 0.035F;
            addLine(lines, pose, x - size, y, z, x + size, y, z);
            addLine(lines, pose, x, y - size, z, x, y + size, z);
            addLine(lines, pose, x, y, z - size, x, y, z + size);
        }
        poseStack.popPose();
    }

    private static void addLine(VertexConsumer lines, PoseStack.Pose pose,
                                float x0, float y0, float z0, float x1, float y1, float z1) {
        lines.addVertex(pose, x0, y0, z0).setColor(255, 255, 255, 230)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
        lines.addVertex(pose, x1, y1, z1).setColor(255, 255, 255, 230)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) renderedThisFrame = 0;
    }

    public static void clearPetCache() {
        PET_CACHE.clear();
        cachedLevel = null;
    }
}
