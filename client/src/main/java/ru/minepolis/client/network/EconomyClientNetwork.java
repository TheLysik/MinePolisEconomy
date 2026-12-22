package ru.minepolis.client.network;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;
import ru.minepolis.common.EconomyMessage;
import ru.minepolis.common.EconomyProtocol;

import java.util.UUID;

public final class EconomyClientNetwork {
    private EconomyClientNetwork() { }

    public static void requestCosmeticPlayers() {
        if (Minecraft.getInstance().getConnection() == null) return;
        send(new EconomyMessage.RequestCosmeticPlayers(), 14);
    }

    public static void requestCosmetics() {
        if (Minecraft.getInstance().getConnection() == null) {
            EconomyClientState.setCosmeticsError("not_connected"); return;
        }
        EconomyClientState.setCosmeticsLoading();
        send(new EconomyMessage.RequestCosmetics(), 10);
    }

    public static void purchaseCosmetic(String id) {
        if (Minecraft.getInstance().getConnection() == null) { EconomyClientState.setCosmeticsError("not_connected"); return; }
        EconomyClientState.setCosmeticAction("PENDING", id);
        send(new EconomyMessage.RequestCosmeticPurchase(id), 11);
    }

    public static void equipCosmetic(String id) {
        if (Minecraft.getInstance().getConnection() == null) { EconomyClientState.setCosmeticsError("not_connected"); return; }
        EconomyClientState.setCosmeticAction("PENDING", id);
        send(new EconomyMessage.RequestCosmeticEquip(id), 12);
    }

    public static void unequipCosmetic() {
        if (Minecraft.getInstance().getConnection() == null) { EconomyClientState.setCosmeticsError("not_connected"); return; }
        EconomyClientState.setCosmeticAction("PENDING", null);
        send(new EconomyMessage.RequestCosmeticUnequip(), 13);
    }

    public static void requestMetro() {
        if (Minecraft.getInstance().getConnection() == null) {
            EconomyClientState.setMetroError("not_connected"); return;
        }
        EconomyClientState.setMetroLoading();
        send(new EconomyMessage.RequestMetro(), 9);
    }


    public static void requestRestrictedOffers() {
        if (Minecraft.getInstance().getConnection() == null) {
            EconomyClientState.setRestrictedOffersError("not_connected");
            return;
        }
        EconomyClientState.setRestrictedOffersLoading();
        send(new EconomyMessage.RequestRestrictedOffers(), 15);
    }

    public static void buyRestrictedOffer(UUID offerId) {
        if (Minecraft.getInstance().getConnection() == null) {
            EconomyClientState.setRestrictedOfferPurchaseResult("not_connected", offerId, null, null);
            return;
        }
        EconomyClientState.setRestrictedOfferPurchasePending(offerId);
        send(new EconomyMessage.RequestBuyRestrictedOffer(offerId, UUID.randomUUID()), 16);
    }

    public static void requestBalance() {
        if (Minecraft.getInstance().getConnection() == null) {
            EconomyClientState.setError("not_connected"); return;
        }
        EconomyClientState.setLoading();
        send(new EconomyMessage.RequestBalance(), 0);
    }

    public static void requestHistory(int page) {
        if (Minecraft.getInstance().getConnection() == null) {
            EconomyClientState.setHistoryError("not_connected"); return;
        }
        if (page < 0 || page > 10_000) return;
        EconomyClientState.setHistoryLoading(page);
        send(new EconomyMessage.RequestHistory(page), 1);
    }

    public static void requestPlayers() {
        if (Minecraft.getInstance().getConnection() == null) {
            EconomyClientState.setPlayersError(); return;
        }
        EconomyClientState.setPlayersLoading();
        send(new EconomyMessage.RequestPlayers(), 2);
    }

    public static void requestBankBalance() {
        if (Minecraft.getInstance().getConnection() == null) {
            EconomyClientState.setBankError("not_connected"); return;
        }
        EconomyClientState.setBankLoading();
        send(new EconomyMessage.RequestBankBalance(), 4);
    }

    public static void bankOperation(boolean deposit, String amount) {
        if (Minecraft.getInstance().getConnection() == null) {
            EconomyClientState.setBankOperationError("not_connected"); return;
        }
        try {
            EconomyClientState.setBankOperationPending(amount);
            send(new EconomyMessage.RequestBankOperation(deposit, amount), 5);
        } catch (IllegalArgumentException exception) {
            EconomyClientState.setBankOperationError("invalid_amount");
        }
    }

    public static void transfer(UUID recipientId, String amount) {
        if (Minecraft.getInstance().getConnection() == null) {
            EconomyClientState.setTransferError("not_connected"); return;
        }
        try {
            EconomyClientState.setTransferPending();
            send(new EconomyMessage.RequestTransfer(recipientId, amount), 3);
        } catch (IllegalArgumentException exception) {
            EconomyClientState.setTransferError("invalid_amount");
        }
    }


    public static void requestContracts(int filter) {
        if (Minecraft.getInstance().getConnection() == null) {
            EconomyClientState.setContractsError("not_connected"); return;
        }
        if (filter < 0 || filter > 2) return;
        EconomyClientState.setContractsLoading(filter);
        send(new EconomyMessage.RequestContracts(filter), 6);
    }

    public static void createContract(String title, String description, String reward) {
        if (Minecraft.getInstance().getConnection() == null) {
            EconomyClientState.setContractOperation("not_connected"); return;
        }
        try {
            EconomyClientState.setContractOperation("PENDING");
            send(new EconomyMessage.RequestCreateContract(title, description, reward), 7);
        } catch (IllegalArgumentException exception) {
            EconomyClientState.setContractOperation("INVALID_AMOUNT");
        }
    }

    public static void contractAction(UUID id, String action) {
        if (Minecraft.getInstance().getConnection() == null) {
            EconomyClientState.setContractOperation("not_connected"); return;
        }
        try {
            EconomyClientState.setContractOperation("PENDING");
            send(new EconomyMessage.RequestContractAction(id, action), 8);
        } catch (IllegalArgumentException exception) {
            EconomyClientState.setContractOperation("INVALID_ACTION");
        }
    }

    private static void send(EconomyMessage message, int requestType) {
        try {
            PacketDistributor.sendToServer(new EconomyRequestPayload(EconomyProtocol.encode(message)));
        } catch (UnsupportedOperationException exception) {
            switch (requestType) {
                case 1 -> EconomyClientState.setHistoryError("server_channel_unavailable");
                case 2 -> EconomyClientState.setPlayersError();
                case 3 -> EconomyClientState.setTransferError("server_channel_unavailable");
                case 4 -> EconomyClientState.setBankError("server_channel_unavailable");
                case 5 -> EconomyClientState.setBankOperationError("server_channel_unavailable");
                case 6 -> EconomyClientState.setContractsError("server_channel_unavailable");
                case 7, 8 -> EconomyClientState.setContractOperation("server_channel_unavailable");
                case 9 -> EconomyClientState.setMetroError("server_channel_unavailable");
                case 10, 11, 12, 13 -> EconomyClientState.setCosmeticsError("server_channel_unavailable");
                case 15 -> EconomyClientState.setRestrictedOffersError("server_channel_unavailable");
                case 16 -> EconomyClientState.setRestrictedOfferPurchaseResult(
                        "server_channel_unavailable", EconomyClientState.restrictedOfferPurchaseId(), null, null);
                default -> EconomyClientState.setError("server_channel_unavailable");
            }
        }
    }

    public static void handleServerPayload(EconomyResponsePayload payload) {
        final EconomyMessage message;
        try { message = EconomyProtocol.decode(payload.data()); }
        catch (IllegalArgumentException exception) {
            EconomyClientState.setError("invalid_server_response");
            EconomyClientState.setHistoryError("invalid_server_response");
            EconomyClientState.setPlayersError();
            EconomyClientState.setTransferError("invalid_server_response");
            EconomyClientState.setContractsError("invalid_server_response");
            EconomyClientState.setMetroError("invalid_server_response");
            EconomyClientState.setCosmeticsError("invalid_server_response");
            EconomyClientState.setRestrictedOffersError("invalid_server_response");
            return;
        }
        if (message instanceof EconomyMessage.CosmeticPlayersResponse response) {
            EconomyClientState.setEquippedPlayers(response);
        } else if (message instanceof EconomyMessage.CosmeticsResponse response) {
            EconomyClientState.setCosmetics(response);
        } else if (message instanceof EconomyMessage.CosmeticActionResponse response) {
            EconomyClientState.setCosmeticAction(response.status(), response.cosmeticId());
            if (!"PENDING".equals(response.status())) requestCosmetics();
        } else if (message instanceof EconomyMessage.MetroResponse response) {
            EconomyClientState.setMetro(response);
        } else if (message instanceof EconomyMessage.RestrictedOffersResponse response) {
            EconomyClientState.setRestrictedOffers(response.entries());
        } else if (message instanceof EconomyMessage.RestrictedOfferPurchaseResponse response) {
            EconomyClientState.setRestrictedOfferPurchaseResult(response.status(), response.offerId(),
                    response.serialNumber(), response.balance());
            if ("SUCCESS".equals(response.status())) requestCosmetics();
        } else if (message instanceof EconomyMessage.BalanceResponse response) {
            EconomyClientState.setBalance(response.balance(), response.currencyName(),
                    response.currencySymbol(), response.decimalPlaces());
        } else if (message instanceof EconomyMessage.HistoryResponse response) {
            EconomyClientState.setHistory(response.entries(), response.page(), response.hasNext());
        } else if (message instanceof EconomyMessage.PlayersResponse response) {
            EconomyClientState.setOnlinePlayers(response.players());
        } else if (message instanceof EconomyMessage.TransferResponse response) {
            EconomyClientState.setTransferResult(response.status(), response.recipientName(), response.amount());
        } else if (message instanceof EconomyMessage.BankBalanceResponse response) {
            EconomyClientState.setBankBalance(response.balance());
        } else if (message instanceof EconomyMessage.ContractsResponse response) {
            EconomyClientState.setContracts(response.entries(), response.filter());
        } else if (message instanceof EconomyMessage.ContractOperationResponse response) {
            EconomyClientState.setContractOperation(response.status());
        } else if (message instanceof EconomyMessage.BankOperationResponse response) {
            EconomyClientState.setBankOperationResult(response.status(), response.amount(),
                    response.walletBalance(), response.bankBalance());
        } else if (message instanceof EconomyMessage.ErrorResponse response) {
            if (EconomyClientState.restrictedOffersStatus() == EconomyClientState.RestrictedOffersStatus.LOADING)
                EconomyClientState.setRestrictedOffersError(response.code());
            else if ("PENDING".equals(EconomyClientState.restrictedOfferPurchaseStatus()))
                EconomyClientState.setRestrictedOfferPurchaseResult(response.code(),
                        EconomyClientState.restrictedOfferPurchaseId(), null, null);
            else if (EconomyClientState.metroStatus() == EconomyClientState.MetroStatus.LOADING)
                EconomyClientState.setMetroError(response.code());
            else if (EconomyClientState.historyStatus() == EconomyClientState.HistoryStatus.LOADING)
                EconomyClientState.setHistoryError(response.code());
            else if (EconomyClientState.playersStatus() == EconomyClientState.PlayersStatus.LOADING)
                EconomyClientState.setPlayersError();
            else if (EconomyClientState.bankOperationStatus() == EconomyClientState.BankOperationStatus.PENDING)
                EconomyClientState.setBankOperationError(response.code());
            else if (EconomyClientState.transferStatus() == EconomyClientState.TransferStatus.PENDING)
                EconomyClientState.setTransferError(response.code());
            else if (EconomyClientState.cosmeticsStatus() == EconomyClientState.CosmeticsStatus.LOADING)
                EconomyClientState.setCosmeticsError(response.code());
            else if (EconomyClientState.contractsStatus() == EconomyClientState.ContractsStatus.LOADING)
                EconomyClientState.setContractsError(response.code());
            else if (EconomyClientState.contractOperationCode() != null && "PENDING".equals(EconomyClientState.contractOperationCode()))
                EconomyClientState.setContractOperation(response.code());
            else if (EconomyClientState.bankStatus() == EconomyClientState.BankStatus.LOADING)
                EconomyClientState.setBankError(response.code());
            else if ("PENDING".equals(EconomyClientState.cosmeticActionCode()))
                EconomyClientState.setCosmeticAction(response.code(), EconomyClientState.cosmeticActionItem());
            else EconomyClientState.setError(response.code());
        }
    }
}
