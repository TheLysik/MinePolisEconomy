package ru.minepolis.client.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import ru.minepolis.client.network.EconomyClientState;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Lightweight client-only cosmetic presentation. Particle work is throttled and
 * restricted to nearby visible players; pets are client-side render-only entities.
 */
public final class CosmeticClientEffects {
    private static final double MAX_RENDER_DISTANCE_SQUARED = 48.0D * 48.0D;
    private static final Map<UUID, LivingEntity> PETS = new HashMap<>();
    private static int tick;
    private static ClientLevel lastLevel;

    private CosmeticClientEffects() { }

    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        Player viewer = minecraft.player;
        if (level == null || viewer == null) {
            PETS.clear();
            lastLevel = null;
            return;
        }
        if (lastLevel != level) {
            PETS.clear();
            lastLevel = level;
        }
        tick++;
        if (tick % 3 != 0) return;

        Map<UUID, String> equipped = EconomyClientState.equippedPlayers();
        for (Player player : level.players()) {
            if (player.isRemoved() || player.isInvisibleTo(viewer)
                    || player.distanceToSqr(viewer) > MAX_RENDER_DISTANCE_SQUARED) continue;
            String id = equipped.get(player.getUUID());
            if (id == null) continue;
            renderParticles(level, player, id);
        }

        Iterator<Map.Entry<UUID, LivingEntity>> iterator = PETS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, LivingEntity> entry = iterator.next();
            boolean present = level.players().stream().anyMatch(player -> player.getUUID().equals(entry.getKey()));
            if (!present) iterator.remove();
        }
    }

    private static void renderParticles(ClientLevel level, Player player, String id) {
        double angle = (player.tickCount * 0.075D) % (Math.PI * 2.0D);
        double radius = 0.48D;
        double x = player.getX() + Math.cos(angle) * radius;
        double z = player.getZ() + Math.sin(angle) * radius;
        switch (id) {
            case "halo_snow", "halo_celestial" -> {
                if (player.tickCount % 9 == 0) {
                    double haloRadius = id.equals("halo_celestial") ? 0.62D : 0.48D;
                    for (int i = 0; i < 8; i++) {
                        double haloAngle = angle * 0.35D + Math.PI * 2.0D * i / 8.0D;
                        level.addParticle(id.equals("halo_celestial") ? ParticleTypes.END_ROD : ParticleTypes.WAX_ON,
                                player.getX() + Math.cos(haloAngle) * haloRadius,
                                player.getY() + 2.12D + Math.sin(haloAngle) * 0.035D,
                                player.getZ() + Math.sin(haloAngle) * haloRadius, 0.0D, 0.006D, 0.0D);
                    }
                }
            }
            case "cherry_drift", "cherry_blossom", "cherry_leaf" -> {
                for (int i = 0; i < 3; i++) {
                    double petalAngle = angle + i * (Math.PI * 2.0D / 3.0D);
                    double height = 0.12D + ((player.tickCount * 0.045D + i * 0.48D) % 1.72D);
                    level.addParticle(ParticleTypes.CHERRY_LEAVES,
                            player.getX() + Math.cos(petalAngle) * radius,
                            player.getY() + height,
                            player.getZ() + Math.sin(petalAngle) * radius,
                            -Math.sin(petalAngle) * 0.018D, 0.028D, Math.cos(petalAngle) * 0.018D);
                }
            }
            case "aura_mint", "moon_orbit" -> {
                double auraAngle = angle * 1.4D;
                for (int i = 0; i < 2; i++) {
                    double orbit = auraAngle + i * Math.PI;
                    level.addParticle(id.equals("moon_orbit") ? ParticleTypes.END_ROD : ParticleTypes.HAPPY_VILLAGER,
                            player.getX() + Math.cos(orbit) * 0.72D,
                            player.getY() + 0.75D + Math.sin(orbit * 1.7D) * 0.35D,
                            player.getZ() + Math.sin(orbit) * 0.72D, 0.0D, 0.01D, 0.0D);
                }
            }
            case "starfall" -> level.addParticle(ParticleTypes.FIREWORK,
                    player.getX() + Math.cos(angle) * 0.45D,
                    player.getY() + 1.9D + Math.sin(angle * 2.0D) * 0.18D,
                    player.getZ() + Math.sin(angle) * 0.45D, 0.0D, -0.035D, 0.0D);
            case "phoenix_crown" -> level.addParticle(ParticleTypes.FLAME,
                    player.getX() + Math.cos(angle) * 0.58D,
                    player.getY() + 2.0D,
                    player.getZ() + Math.sin(angle) * 0.58D, 0.0D, 0.025D, 0.0D);
            case "fox_companion", "cat_companion", "spirit_fox" -> {
                // The companion itself is rendered as a small vanilla animal in onRenderPlayer.
                if (player.tickCount % 12 == 0) {
                    level.addParticle(ParticleTypes.HAPPY_VILLAGER,
                            player.getX() + Math.cos(angle) * 0.7D,
                            player.getY() + 0.45D,
                            player.getZ() + Math.sin(angle) * 0.7D, 0.0D, 0.02D, 0.0D);
                }
            }
            default -> { }
        }
    }

    public static void onRenderPlayer(RenderPlayerEvent.Post event) {
        Player player = event.getEntity();
        String id = EconomyClientState.equippedPlayers().get(player.getUUID());
        if (id == null || !id.endsWith("_companion") && !id.equals("spirit_fox")) return;

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null
                || player.distanceToSqr(minecraft.player) > MAX_RENDER_DISTANCE_SQUARED) return;

        LivingEntity pet = PETS.get(player.getUUID());
        boolean wrongPet = pet != null && (id.equals("cat_companion") ? !(pet instanceof Cat) : !(pet instanceof Fox));
        if (pet == null || wrongPet) {
            pet = createPet(player, id);
            if (pet == null) return;
            PETS.put(player.getUUID(), pet);
        }
        pet.tickCount = player.tickCount;
        net.minecraft.world.phys.Vec3 movement = player.getDeltaMovement();
        boolean moving = movement.horizontalDistanceSqr() > 0.0025D;
        float movementYaw = moving
                ? (float) (Math.atan2(movement.z, movement.x) * (180.0D / Math.PI)) - 90.0F
                : player.getYRot();
        float idlePhase = (player.tickCount + event.getPartialTick()) * 0.075F;
        pet.setYRot(movementYaw);
        pet.setYBodyRot(movementYaw);
        pet.setYHeadRot(movementYaw + (float) Math.sin(idlePhase) * (moving ? 7.0F : 20.0F));

        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        // Small damped-looking idle motion keeps the companion from appearing rigid.
        double bob = Math.sin((player.tickCount + event.getPartialTick()) * 0.16D) * 0.035D;
        double sideSway = Math.sin(idlePhase * 0.65D) * 0.045D;
        double trailingOffset = moving ? 0.48D : 0.40D;
        pose.translate(0.58D + sideSway,
                (player.isCrouching() ? -0.18D : -0.38D) + bob,
                trailingOffset);
        float scale = id.equals("spirit_fox") ? 0.92F : 0.82F;
        pose.scale(scale, scale, scale);
        minecraft.getEntityRenderDispatcher().render(pet, 0.0D, 0.0D, 0.0D,
                movementYaw, event.getPartialTick(), pose, event.getMultiBufferSource(),
                event.getPackedLight());
        pose.popPose();
    }

    private static LivingEntity createPet(Player owner, String id) {
        if (id.equals("cat_companion")) {
            Cat cat = EntityType.CAT.create(owner.level());
            if (cat == null) return null;
            cat.setBaby(false);
            cat.setNoAi(true);
            cat.setSilent(true);
            return cat;
        }
        Fox fox = EntityType.FOX.create(owner.level());
        if (fox == null) return null;
        fox.setBaby(false);
        fox.setNoAi(true);
        fox.setSilent(true);
        return fox;
    }

    public static void clear() {
        PETS.clear();
        lastLevel = null;
        tick = 0;
    }
}
