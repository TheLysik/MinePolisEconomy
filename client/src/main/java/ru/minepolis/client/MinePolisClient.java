package ru.minepolis.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.javafmlmod.FMLJavaModLoadingContext;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import ru.minepolis.client.gui.EconomyScreen;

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

    public MinePolisClient() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        modEventBus.addListener(this::registerKeyMappings);
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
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
