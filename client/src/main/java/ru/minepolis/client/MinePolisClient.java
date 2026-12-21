package ru.minepolis.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.lwjgl.glfw.GLFW;
import ru.minepolis.client.gui.EconomyScreen;
import ru.minepolis.client.gui.CosmeticsScreen;
import ru.minepolis.client.cosmetics.CosmeticRenderHandler;
import ru.minepolis.client.network.CosmeticsClientState;
import ru.minepolis.client.network.EconomyClientNetwork;
import ru.minepolis.client.network.EconomyClientState;
import ru.minepolis.client.network.EconomyRequestPayload;
import ru.minepolis.client.network.EconomyResponsePayload;

/** NeoForge client entry point. */
@Mod(MinePolisClient.MOD_ID)
public final class MinePolisClient {

    public static final String MOD_ID = "minepolis_client";

    private static final KeyMapping OPEN_ECONOMY = new KeyMapping(
            "key.minepolis.open_menu",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_M,
            "key.categories.misc"
    );
    private static final KeyMapping OPEN_COSMETICS = new KeyMapping(
            "key.minepolis.open_cosmetics",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K,
            "key.categories.misc"
    );
    private static final KeyMapping TOGGLE_COSMETICS = new KeyMapping(
            "key.minepolis.toggle_cosmetics",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_O,
            "key.categories.misc"
    );

    public MinePolisClient(IEventBus modEventBus) {
        modEventBus.addListener(this::registerKeyMappings);
        modEventBus.addListener(this::registerPayloads);
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
        NeoForge.EVENT_BUS.addListener(this::onClientLoggingOut);
        NeoForge.EVENT_BUS.addListener(CosmeticRenderHandler::onRenderPlayer);
        NeoForge.EVENT_BUS.addListener(CosmeticRenderHandler::onRenderLevelStage);
    }

    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();

        registrar.playToServer(EconomyRequestPayload.TYPE, EconomyRequestPayload.STREAM_CODEC,
                (payload, context) -> {
                    // Requests are handled by Paper's Bukkit Messenger, not by a NeoForge server.
                });

        registrar.playToClient(EconomyResponsePayload.TYPE, EconomyResponsePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> EconomyClientNetwork.handleServerPayload(payload)
                ));
    }

    private void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        EconomyClientState.reset();
        CosmeticsClientState.reset();
    }

    private void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(OPEN_ECONOMY);
        event.register(OPEN_COSMETICS);
        event.register(TOGGLE_COSMETICS);
    }

    private void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();

        while (OPEN_ECONOMY.consumeClick()) {
            if (minecraft.screen == null) {
                minecraft.setScreen(new EconomyScreen());
            } else if (minecraft.screen instanceof EconomyScreen screen) {
                screen.requestClose();
            }
        }
        while (OPEN_COSMETICS.consumeClick()) {
            if (minecraft.screen == null) minecraft.setScreen(new CosmeticsScreen());
        }
        while (TOGGLE_COSMETICS.consumeClick()) {
            boolean visible = CosmeticsClientState.toggleVisibility();
            if (minecraft.player != null) {
                minecraft.player.displayClientMessage(
                        net.minecraft.network.chat.Component.literal(visible
                                ? "§aЧужие аксессуары включены"
                                : "§eЧужие аксессуары скрыты"), true);
            }
        }
    }
}
