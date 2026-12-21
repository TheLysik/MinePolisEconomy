package ru.minepolis.client.network;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;
import ru.minepolis.common.EconomyMessage;
import ru.minepolis.common.EconomyProtocol;

public final class EconomyClientNetwork {

    private EconomyClientNetwork() {
    }

    public static void requestBalance() {
        if (Minecraft.getInstance().getConnection() == null) {
            EconomyClientState.setError("not_connected");
            return;
        }

        EconomyClientState.setLoading();
        try {
            PacketDistributor.sendToServer(
                    new EconomyRequestPayload(EconomyProtocol.encode(new EconomyMessage.RequestBalance()))
            );
        } catch (UnsupportedOperationException exception) {
            // A Paper server must announce the plugin channel first. If the
            // plugin is disabled or not installed, show an error instead of
            // crashing the client while opening the screen.
            EconomyClientState.setError("server_channel_unavailable");
        }
    }

    public static void handleServerPayload(EconomyResponsePayload payload) {
        final EconomyMessage message;
        try {
            message = EconomyProtocol.decode(payload.data());
        } catch (IllegalArgumentException exception) {
            EconomyClientState.setError("invalid_server_response");
            return;
        }

        if (message instanceof EconomyMessage.BalanceResponse response) {
            EconomyClientState.setBalance(
                    response.balance(),
                    response.currencyName(),
                    response.currencySymbol(),
                    response.decimalPlaces()
            );
        } else if (message instanceof EconomyMessage.ErrorResponse response) {
            EconomyClientState.setError(response.code());
        }
    }
}
