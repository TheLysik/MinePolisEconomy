package ru.minepolis.client;

import net.neoforged.fml.common.Mod;

/**
 * NeoForge client entry point.
 *
 * Client UI, key mappings and cosmetic rendering are added in dedicated steps.
 */
@Mod(MinePolisClient.MOD_ID)
public final class MinePolisClient {

    public static final String MOD_ID = "minepolis_client";

    public MinePolisClient() {
        // Intentionally minimal: keep the first project milestone easy to verify.
    }
}
