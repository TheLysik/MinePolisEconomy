package ru.minepolis.client.cosmetic;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import ru.minepolis.client.network.EconomyClientState;

import java.util.Map;

/**
 * Client-only cosmetic particles. No companion entities are spawned or rendered.
 * Emission is throttled and limited to visible players in a short radius.
 */
public final class CosmeticClientEffects {
    private static final double MAX_RENDER_DISTANCE_SQUARED = 36.0D * 36.0D;
    private static int tick;

    private CosmeticClientEffects() { }

    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        Player viewer = minecraft.player;
        if (level == null || viewer == null) {
            tick = 0;
            return;
        }
        tick++;
        if (tick % 2 != 0) return;

        Map<java.util.UUID, String> equipped = EconomyClientState.equippedPlayers();
        for (Player player : level.players()) {
            if (player.isRemoved() || player.isInvisibleTo(viewer)
                    || player.distanceToSqr(viewer) > MAX_RENDER_DISTANCE_SQUARED) continue;
            String id = equipped.get(player.getUUID());
            if (id != null) renderParticles(level, player, id, tick);
        }
    }

    private static void renderParticles(ClientLevel level, Player player, String id, int tick) {
        double phase = (player.tickCount * 0.035D) % (Math.PI * 2.0D);
        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();

        switch (id) {
            case "halo_snow", "halo_celestial" -> {
                int count = id.equals("halo_celestial") ? 12 : 10;
                double radius = id.equals("halo_celestial") ? 0.62D : 0.48D;
                for (int i = 0; i < count; i++) {
                    double a = phase * 0.28D + Math.PI * 2.0D * i / count;
                    level.addParticle(id.equals("halo_celestial")
                                    ? ParticleTypes.END_ROD : ParticleTypes.WAX_ON,
                            x + Math.cos(a) * radius, y + 2.12D + Math.sin(a) * 0.035D,
                            z + Math.sin(a) * radius, 0.0D, 0.004D, 0.0D);
                }
            }
            case "cherry_drift", "cherry_blossom", "cherry_leaf" -> {
                int count = id.equals("cherry_blossom") ? 5 : 3;
                for (int i = 0; i < count; i++) {
                    double a = phase + i * (Math.PI * 2.0D / count);
                    double height = 0.12D + ((player.tickCount * 0.025D + i * 0.43D) % 1.72D);
                    level.addParticle(ParticleTypes.CHERRY_LEAVES,
                            x + Math.cos(a) * 0.56D, y + height, z + Math.sin(a) * 0.56D,
                            -Math.sin(a) * 0.012D, 0.018D, Math.cos(a) * 0.012D);
                }
            }
            case "aura_mint", "moon_orbit" -> {
                int count = id.equals("moon_orbit") ? 4 : 3;
                for (int i = 0; i < count; i++) {
                    double a = phase * 1.25D + i * (Math.PI * 2.0D / count);
                    level.addParticle(id.equals("moon_orbit")
                                    ? ParticleTypes.END_ROD : ParticleTypes.HAPPY_VILLAGER,
                            x + Math.cos(a) * 0.72D,
                            y + 0.8D + Math.sin(a * 1.7D) * 0.34D,
                            z + Math.sin(a) * 0.72D, 0.0D, 0.008D, 0.0D);
                }
            }
            case "starfall" -> {
                for (int i = 0; i < 3; i++) {
                    double a = phase + i * 2.1D;
                    level.addParticle(ParticleTypes.FIREWORKS_SPARK,
                            x + Math.cos(a) * 0.52D, y + 1.6D + (i * 0.12D),
                            z + Math.sin(a) * 0.52D, 0.0D, -0.025D, 0.0D);
                }
            }
            case "phoenix_crown" -> {
                for (int i = 0; i < 8; i++) {
                    double a = phase * 0.45D + Math.PI * 2.0D * i / 8.0D;
                    level.addParticle(ParticleTypes.FLAME,
                            x + Math.cos(a) * 0.58D, y + 2.0D,
                            z + Math.sin(a) * 0.58D, 0.0D, 0.018D, 0.0D);
                }
            }
            case "electric_arc" -> {
                for (int i = 0; i < 5; i++) {
                    double a = phase * 1.8D + i * (Math.PI * 2.0D / 5.0D);
                    double h = 0.25D + (i % 3) * 0.48D;
                    level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                            x + Math.cos(a) * 0.62D, y + h,
                            z + Math.sin(a) * 0.62D, 0.0D, 0.012D, 0.0D);
                }
            }
            case "golden_sparks" -> {
                for (int i = 0; i < 4; i++) {
                    double a = phase + i * 1.57D;
                    level.addParticle(ParticleTypes.WAX_ON,
                            x + Math.cos(a) * 0.34D, y + 0.08D + i * 0.12D,
                            z + Math.sin(a) * 0.34D, 0.0D, 0.045D, 0.0D);
                }
            }
            case "rune_circle" -> {
                for (int i = 0; i < 8; i++) {
                    double a = phase * 0.35D + Math.PI * 2.0D * i / 8.0D;
                    level.addParticle(ParticleTypes.ENCHANT,
                            x + Math.cos(a) * 0.92D, y + 0.9D + Math.sin(a * 2.0D) * 0.16D,
                            z + Math.sin(a) * 0.92D, 0.0D, 0.006D, 0.0D);
                }
            }
            case "ice_shards" -> {
                for (int i = 0; i < 4; i++) {
                    double a = phase * 0.65D + i * (Math.PI * 2.0D / 4.0D);
                    level.addParticle(ParticleTypes.SNOWFLAKE,
                            x + Math.cos(a) * 0.48D, y + 1.35D + Math.sin(a * 2.0D) * 0.22D,
                            z + Math.sin(a) * 0.48D, 0.0D, 0.012D, 0.0D);
                }
            }
            case "ember_trail" -> {
                if (player.getDeltaMovement().horizontalDistanceSqr() > 0.0025D) {
                    for (int i = 0; i < 3; i++) {
                        level.addParticle(ParticleTypes.FLAME,
                                x + (Math.random() - 0.5D) * 0.45D, y + 0.08D + i * 0.09D,
                                z + (Math.random() - 0.5D) * 0.45D, 0.0D, 0.025D, 0.0D);
                    }
                }
            }
            case "stardust_trail" -> {
                if (player.getDeltaMovement().horizontalDistanceSqr() > 0.0025D) {
                    for (int i = 0; i < 4; i++) {
                        double a = phase + i * 1.57D;
                        level.addParticle(ParticleTypes.END_ROD,
                                x + Math.cos(a) * 0.42D, y + 0.18D + i * 0.11D,
                                z + Math.sin(a) * 0.42D, 0.0D, 0.014D, 0.0D);
                    }
                }
            }
            default -> { }
        }
    }

    public static void clear() {
        tick = 0;
    }
}