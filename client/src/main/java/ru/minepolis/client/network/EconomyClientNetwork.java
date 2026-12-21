package ru.minepolis.client.network;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;
import ru.minepolis.common.EconomyMessage;
import ru.minepolis.common.EconomyProtocol;

public final class EconomyClientNetwork {
    private EconomyClientNetwork() { }

    public static void requestBalance() {
        if (Minecraft.getInstance().getConnection() == null) {
            EconomyClientState.setError("not_connected");
            return;
        }
        EconomyClientState.setLoading();
        send(new EconomyMessage.RequestBalance(), false);
    }

    public static void requestHistory(int page) {
        if (Minecraft.getInstance().getConnection() == null) {
            EconomyClientState.setHistoryError("not_connected");
            return;
        }
        if (page < 0 || page > 10_000) return;
        EconomyClientState.setHistoryLoading(page);
        send(new EconomyMessage.RequestHistory(page), true);
    }

    private static void send(EconomyMessage message, boolean history) {
        try {
            PacketDistributor.sendToServer(new EconomyRequestPayload(EconomyProtocol.encode(message)));
        } catch (UnsupportedOperationException exception) {
            if (history) EconomyClientState.setHistoryError("server_channel_unavailable");
            else EconomyClientState.setError("server_channel_unavailable");
        }
    }

    public static void handleServerPayload(EconomyResponsePayload payload) {
        final EconomyMessage message;
        try { message = EconomyProtocol.decode(payload.data()); }
        catch (IllegalArgumentException exception) {
            EconomyClientState.setError("invalid_server_response");
            EconomyClientState.setHistoryError("invalid_server_response");
            return;
        }
        if (message instanceof EconomyMessage.BalanceResponse response) {
            EconomyClientState.setBalance(response.balance(), response.currencyName(),
                    response.currencySymbol(), response.decimalPlaces());
        } else if (message instanceof EconomyMessage.HistoryResponse response) {
            EconomyClientState.setHistory(response.entries(), response.page(), response.hasNext());
        } else if (message instanceof EconomyMessage.ErrorResponse response) {
            if ("history_unavailable".equals(response.code()) || "invalid_history_page".equals(response.code()))
                EconomyClientState.setHistoryError(response.code());
            else EconomyClientState.setError(response.code());
        }
    }
}
