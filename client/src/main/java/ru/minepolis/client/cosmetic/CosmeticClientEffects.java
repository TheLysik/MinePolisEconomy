package ru.minepolis.client.cosmetic;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import ru.minepolis.client.network.EconomyClientState;

import java.util.Map;
import java.util.UUID;

/**
 * Lightweight client-only cosmetic particles. No companion entities are
 * spawned or rendered; work is throttled and limited to nearby visible players.
 */
public final class CosmeticClientEffects {
    private static final double MAX_RENDER_DISTANCE_SQUARED = 48.0D * 48.0D;
    private static final int TICK_INTERVAL = 3;
    private static int tick;
    private static ClientLevel lastLevel;

    private CosmeticClientEffects() { }

    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        Player viewer = minecraft.player;
        if (level == null || viewer == null) {
            lastLevel = null;
            tick = 0;
            return;
        }
        if (lastLevel != level) {
            lastLevel = level;
            tick = 0;
        }
        if (++tick % TICK_INTERVAL != 0) return;

        Map<UUID, String> equipped = EconomyClientState.equippedPlayers();
        for (Player player : level.players()) {
            if (player.isRemoved() || player.isInvisibleTo(viewer)
                    || player.distanceToSqr(viewer) > MAX_RENDER_DISTANCE_SQUARED) continue;
            String id = equipped.get(player.getUUID());
            if (id != null) renderParticles(level, player, id);
        }
    }

    private static void renderParticles(ClientLevel level, Player player, String id) {
        double phase = (player.tickCount * 0.075D) % (Math.PI * 2.0D);
        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        double c = Math.cos(phase);
        double s = Math.sin(phase);

        switch (id) {
            case "halo_snow" -> {
                if (player.tickCount % 9 == 0) {
                    for (int i = 0; i < 6; i++) {
                        double a = phase * 0.35D + Math.PI * 2.0D * i / 6.0D;
                        level.addParticle(ParticleTypes.WAX_ON,
                                x + Math.cos(a) * 0.48D, y + 2.12D,
                                z + Math.sin(a) * 0.48D, 0.0D, 0.004D, 0.0D);
                    }
                }
            }
            case "cherry_drift", "cherry_blossom", "cherry_leaf" -> {
                int count = id.equals("cherry_blossom") ? 3 : 2;
                for (int i = 0; i < count; i++) {
                    double a = phase + i * (Math.PI * 2.0D / count);
                    double height = 0.12D + ((player.tickCount * 0.045D + i * 0.48D) % 1.72D);
                    level.addParticle(ParticleTypes.CHERRY_LEAVES,
                            x + Math.cos(a) * 0.48D, y + height, z + Math.sin(a) * 0.48D,
                            -Math.sin(a) * 0.012D, 0.018D, Math.cos(a) * 0.012D);
                }
            }
            case "aura_mint" -> {
                for (int i = 0; i < 2; i++) {
                    double a = phase * 1.2D + i * Math.PI;
                    level.addParticle(ParticleTypes.HAPPY_VILLAGER,
                            x + Math.cos(a) * 0.68D, y + 0.8D + Math.sin(a * 1.7D) * 0.3D,
                            z + Math.sin(a) * 0.68D, 0.0D, 0.008D, 0.0D);
                }
            }
            case "moon_orbit" -> {
                if (player.tickCount % 2 == 0) {
                    double a = phase * 0.8D;
                    level.addParticle(ParticleTypes.END_ROD,
                            x + Math.cos(a) * 0.72D, y + 0.9D + Math.sin(a * 1.4D) * 0.38D,
                            z + Math.sin(a) * 0.72D, 0.0D, 0.006D, 0.0D);
                }
            }
            case "electric_arc" -> {
                if (player.tickCount % 2 == 0) {
                    level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                            x + c * 0.58D, y + 0.65D + Math.sin(phase * 2.0D) * 0.6D,
                            z + s * 0.58D, -s * 0.025D, 0.01D, c * 0.025D);
                    level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                            x - c * 0.42D, y + 1.35D + Math.cos(phase * 1.7D) * 0.25D,
                            z - s * 0.42D, s * 0.02D, 0.0D, -c * 0.02D);
                }
            }
            case "golden_sparks" -> {
                level.addParticle(ParticleTypes.WAX_ON,
                        x + c * 0.42D, y + 1.2D + Math.sin(phase * 2.0D) * 0.25D,
                        z + s * 0.42D, 0.0D, 0.018D, 0.0D);
                if (player.tickCount % 6 == 0) {
                    level.addParticle(ParticleTypes.FIREWORK,
                            x - c * 0.38D, y + 1.55D, z - s * 0.38D, 0.0D, 0.015D, 0.0D);
                }
            }
            case "rune_circle" -> {
                for (int i = 0; i < 2; i++) {
                    double a = phase * 0.65D + i * Math.PI;
                    level.addParticle(ParticleTypes.ENCHANT,
                            x + Math.cos(a) * 0.82D, y + 0.12D,
                            z + Math.sin(a) * 0.82D, 0.0D, 0.025D, 0.0D);
                }
                if (player.tickCount % 9 == 0) {
                    level.addParticle(ParticleTypes.TOTEM_OF_UNDYING,
                            x, y + 1.25D, z, 0.0D, 0.035D, 0.0D);
                }
            }
            case "ice_shards" -> {
                if (player.tickCount % 2 == 0) {
                    double a = phase * 0.7D;
                    level.addParticle(ParticleTypes.SNOWFLAKE,
                            x + Math.cos(a) * 0.64D, y + 0.45D + Math.sin(a * 2.0D) * 0.55D,
                            z + Math.sin(a) * 0.64D, 0.0D, 0.012D, 0.0D);
                    level.addParticle(ParticleTypes.SNOWFLAKE,
                            x - Math.cos(a) * 0.64D, y + 1.45D - Math.sin(a * 2.0D) * 0.35D,
                            z - Math.sin(a) * 0.64D, 0.0D, 0.006D, 0.0D);
                }
            }
            case "ember_trail" -> {
                if (player.tickCount % 2 == 0) {
                    level.addParticle(ParticleTypes.ASH,
                            x - player.getDeltaMovement().x * 1.5D,
                            y + 0.15D, z - player.getDeltaMovement().z * 1.5D,
                            0.0D, 0.018D, 0.0D);
                    level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                            x + c * 0.32D, y + 0.75D, z + s * 0.32D,
                            0.0D, 0.012D, 0.0D);
                }
            }
            case "starfall" -> {
                level.addParticle(ParticleTypes.FIREWORK,
                        x + c * 0.45D, y + 1.9D + Math.sin(phase * 2.0D) * 0.18D,
                        z + s * 0.45D, 0.0D, -0.025D, 0.0D);
                if (player.tickCount % 6 == 0) {
                    level.addParticle(ParticleTypes.END_ROD,
                            x - c * 0.5D, y + 1.65D, z - s * 0.5D, 0.0D, -0.01D, 0.0D);
                }
            }
            case "phoenix_crown" -> {
                if (player.tickCount % 2 == 0) {
                    double a = phase * 0.55D;
                    level.addParticle(ParticleTypes.FLAME,
                            x + Math.cos(a) * 0.58D, y + 2.0D,
                            z + Math.sin(a) * 0.58D, 0.0D, 0.018D, 0.0D);
                }
                if (player.tickCount % 12 == 0) {
                    level.addParticle(ParticleTypes.TOTEM_OF_UNDYING,
                            x, y + 1.85D, z, 0.0D, 0.02D, 0.0D);
                }
            }
            case "starlight" -> {
                if (player.tickCount % 2 == 0) {
                    level.addParticle(ParticleTypes.END_ROD,
                            x - player.getDeltaMovement().x * 1.4D + c * 0.18D,
                            y + 0.25D, z - player.getDeltaMovement().z * 1.4D + s * 0.18D,
                            0.0D, 0.012D, 0.0D);
                }
            }
            default -> { }
        }
    }

    public static void clear() {
        lastLevel = null;
        tick = 0;
    }
}
