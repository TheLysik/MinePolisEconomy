package ru.minepolis.client.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import ru.minepolis.common.EconomyProtocol;

/** Server-to-client response plugin message. */
public record EconomyResponsePayload(byte[] data) implements CustomPacketPayload {

    public static final Type<EconomyResponsePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("minepolis", "economy_response")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, EconomyResponsePayload> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, payload) -> buffer.writeBytes(payload.data),
                    buffer -> {
                        int length = buffer.readableBytes();
                        if (length < 2 || length > EconomyProtocol.MAX_MESSAGE_SIZE) {
                            throw new IllegalArgumentException("Invalid MinePolis payload size.");
                        }
                        byte[] data = new byte[length];
                        buffer.readBytes(data);
                        return new EconomyResponsePayload(data);
                    }
            );

    public EconomyResponsePayload {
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
