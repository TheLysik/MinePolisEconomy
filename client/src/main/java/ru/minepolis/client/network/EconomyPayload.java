package ru.minepolis.client.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import ru.minepolis.common.EconomyProtocol;

/**
 * Raw plugin-message body transported through Minecraft's custom payload packet.
 */
public record EconomyPayload(byte[] data) implements CustomPacketPayload {

    public static final Type<EconomyPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("minepolis", "economy")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, EconomyPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, payload) -> buffer.writeByteArray(payload.data),
                    buffer -> new EconomyPayload(buffer.readByteArray(EconomyProtocol.MAX_MESSAGE_SIZE))
            );

    public EconomyPayload {
        if (data == null || data.length < 2 || data.length > EconomyProtocol.MAX_MESSAGE_SIZE) {
            throw new IllegalArgumentException("Invalid MinePolis payload size.");
        }
        data = data.clone();
    }

    @Override
    public byte[] data() {
        return data.clone();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
