package ru.minepolis.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import ru.minepolis.client.gui.EconomyScreen;
import ru.minepolis.client.network.EconomyClientNetwork;
import ru.minepolis.client.network.EconomyClientState;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import ru.minepolis.client.network.EconomyPayload;

/**
 * NeoForge client entry point.
 *
 * Owns client-only input and presentation. All authoritative economy data
 * will be supplied by the Paper server through the shared network protocol.
 */
@Mod(MinePolisClient.MOD_ID)
public final class MinePolisClient {

    public static final String MOD_ID = "minepolis_client";

    private static final KeyMapping OPEN_ECONOMY = new KeyMapping(
            "key.minepolis.open_menu",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_M,
            "key.categories.misc"
    );

    public MinePolisClient(IEventBus modEventBus) {
        modEventBus.addListener(this::registerKeyMappings);
        modEventBus.addListener(this::registerPayloads);
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
        NeoForge.EVENT_BUS.addListener(this::onClientLoggingOut);
    }

    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToServer(EconomyPayload.TYPE, EconomyPayload.STREAM_CODEC,
                (payload, context) -> {
                    // Paper handles this vanilla plugin message through Bukkit's Messenger API.
                });
        registrar.playToClient(EconomyPayload.TYPE, EconomyPayload.STREAM_CODEC,
                (payload, context) -> EconomyClientNetwork.handleServerPayload(payload));
    }

    private void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        EconomyClientState.reset();
    }

    private void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(OPEN_ECONOMY);
    }

    private void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();

        while (OPEN_ECONOMY.consumeClick()) {
            if (minecraft.screen == null) {
                minecraft.setScreen(new EconomyScreen());
            } else if (minecraft.screen instanceof EconomyScreen) {
                minecraft.setScreen(null);
            }
        }
    }
}
