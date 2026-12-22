package ru.minepolis.economy.network;

import org.junit.jupiter.api.Test;
import ru.minepolis.common.EconomyMessage;
import ru.minepolis.common.EconomyProtocol;
import ru.minepolis.common.CosmeticCatalog;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class EconomyProtocolTest {

    @Test
    void requestAndResponseUseDistinctMinecraftChannels() {
        assertNotEquals(EconomyProtocol.REQUEST_CHANNEL, EconomyProtocol.RESPONSE_CHANNEL);
        assertEquals("minepolis:economy_request", EconomyProtocol.REQUEST_CHANNEL);
        assertEquals("minepolis:economy_response", EconomyProtocol.RESPONSE_CHANNEL);
    }

    @Test
    void requestBalanceRoundTrips() {
        byte[] encoded = EconomyProtocol.encode(new EconomyMessage.RequestBalance());
        assertInstanceOf(EconomyMessage.RequestBalance.class, EconomyProtocol.decode(encoded));
    }

    @Test
    void balanceResponseRoundTripsWithoutFloatingPointLoss() {
        EconomyMessage.BalanceResponse expected = new EconomyMessage.BalanceResponse(
                new BigDecimal("123456789.1200"), "Арконы", "✦", 4);

        EconomyMessage decoded = EconomyProtocol.decode(EconomyProtocol.encode(expected));

        assertInstanceOf(EconomyMessage.BalanceResponse.class, decoded);
        EconomyMessage.BalanceResponse actual = (EconomyMessage.BalanceResponse) decoded;
        assertEquals(expected.balance(), actual.balance());
        assertEquals(expected.currencyName(), actual.currencyName());
        assertEquals(expected.currencySymbol(), actual.currencySymbol());
        assertEquals(expected.decimalPlaces(), actual.decimalPlaces());
    }

    @Test
    void historyRequestRoundTrips() {
        EconomyMessage.RequestHistory expected = new EconomyMessage.RequestHistory(7);
        assertEquals(expected, EconomyProtocol.decode(EconomyProtocol.encode(expected)));
    }

    @Test
    void historyResponseRoundTrips() {
        EconomyMessage.TransactionEntry entry = new EconomyMessage.TransactionEntry(
                "TRANSFER_RECEIVED", "125.50", "225.50", "PlayerTwo",
                "Перевод игроку", 1_798_000_000_000L);
        EconomyMessage.HistoryResponse expected = new EconomyMessage.HistoryResponse(2, true, java.util.List.of(entry));
        assertEquals(expected, EconomyProtocol.decode(EconomyProtocol.encode(expected)));
    }

    @Test
    void rejectsHistoryPagesOutsideBounds() {
        assertThrows(IllegalArgumentException.class, () -> new EconomyMessage.RequestHistory(-1));
        assertThrows(IllegalArgumentException.class, () -> new EconomyMessage.RequestHistory(10_001));
    }

    @Test
    void onlinePlayerListRoundTrips() {
        EconomyMessage.PlayersResponse expected = new EconomyMessage.PlayersResponse(List.of(
                new EconomyMessage.PlayerEntry(UUID.fromString("123e4567-e89b-12d3-a456-426614174000"), "PlayerOne")));
        assertEquals(expected, EconomyProtocol.decode(EconomyProtocol.encode(expected)));
    }

    @Test
    void transferRequestAndResponseRoundTrip() {
        EconomyMessage.RequestTransfer request = new EconomyMessage.RequestTransfer(
                UUID.fromString("123e4567-e89b-12d3-a456-426614174000"), "125.50");
        assertEquals(request, EconomyProtocol.decode(EconomyProtocol.encode(request)));
        EconomyMessage.TransferResponse response = new EconomyMessage.TransferResponse(
                "SUCCESS", "PlayerTwo", "125.50");
        assertEquals(response, EconomyProtocol.decode(EconomyProtocol.encode(response)));
    }

    @Test
    void rejectsInvalidTransferAmount() {
        assertThrows(IllegalArgumentException.class, () -> new EconomyMessage.RequestTransfer(
                UUID.randomUUID(), "-1"));
        assertThrows(IllegalArgumentException.class, () -> new EconomyMessage.RequestTransfer(
                UUID.randomUUID(), "not-a-number"));
    }


    @Test
    void bankMessagesRoundTrip() {
        EconomyMessage.RequestBankBalance balanceRequest = new EconomyMessage.RequestBankBalance();
        assertEquals(balanceRequest, EconomyProtocol.decode(EconomyProtocol.encode(balanceRequest)));

        EconomyMessage.BankBalanceResponse balance = new EconomyMessage.BankBalanceResponse(
                new BigDecimal("9876.50"));
        assertEquals(balance, EconomyProtocol.decode(EconomyProtocol.encode(balance)));

        EconomyMessage.RequestBankOperation deposit = new EconomyMessage.RequestBankOperation(true, "125.50");
        assertEquals(deposit, EconomyProtocol.decode(EconomyProtocol.encode(deposit)));

        EconomyMessage.BankOperationResponse response = new EconomyMessage.BankOperationResponse(
                "SUCCESS", "125.50", new BigDecimal("874.50"), new BigDecimal("125.50"));
        assertEquals(response, EconomyProtocol.decode(EconomyProtocol.encode(response)));
    }

    @Test
    void rejectsNegativeBankBalancesAndInvalidBankOperations() {
        assertThrows(IllegalArgumentException.class,
                () -> new EconomyMessage.BankBalanceResponse(new BigDecimal("-0.01")));
        assertThrows(IllegalArgumentException.class,
                () -> new EconomyMessage.RequestBankOperation(false, "0"));
        assertThrows(IllegalArgumentException.class,
                () -> new EconomyMessage.BankOperationResponse("SUCCESS", "1", null, new BigDecimal("1")));
    }


    @Test
    void contractRequestsRoundTripWithRussianText() {
        EconomyMessage.RequestContracts list = new EconomyMessage.RequestContracts(1);
        assertEquals(list, EconomyProtocol.decode(EconomyProtocol.encode(list)));

        EconomyMessage.RequestCreateContract create = new EconomyMessage.RequestCreateContract(
                "Срубить лес рядом с домом", "Срубить деревья и сложить брёвна у забора.", "125.50");
        assertEquals(create, EconomyProtocol.decode(EconomyProtocol.encode(create)));

        EconomyMessage.RequestContractAction action = new EconomyMessage.RequestContractAction(
                UUID.fromString("123e4567-e89b-12d3-a456-426614174000"), "ACCEPT");
        assertEquals(action, EconomyProtocol.decode(EconomyProtocol.encode(action)));
    }

    @Test
    void contractListAndOperationResponsesRoundTrip() {
        UUID id = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
        EconomyMessage.ContractEntry entry = new EconomyMessage.ContractEntry(
                id, UUID.randomUUID(), null, "Срубить лес",
                "Срубить деревья рядом с домом и сложить брёвна.", "250", "OPEN",
                "Заказчик", null, 1_798_000_000_000L);
        EconomyMessage.ContractsResponse response = new EconomyMessage.ContractsResponse(0, List.of(entry));
        assertEquals(response, EconomyProtocol.decode(EconomyProtocol.encode(response)));

        EconomyMessage.ContractOperationResponse operation =
                new EconomyMessage.ContractOperationResponse("SUCCESS", id);
        assertEquals(operation, EconomyProtocol.decode(EconomyProtocol.encode(operation)));
    }


    @Test
    void metroSchemeRoundTripsWithCyrillicNamesAndTransfers() {
        EconomyMessage.MetroResponse expected = new EconomyMessage.MetroResponse(
                List.of(new EconomyMessage.MetroLineEntry("red", "Красная линия", 0xE84A5F),
                        new EconomyMessage.MetroLineEntry("blue", "Синяя линия", 0x3977D5)),
                List.of(new EconomyMessage.MetroStationEntry("red", "central", "Центральная", 500, 500, 1),
                        new EconomyMessage.MetroStationEntry("blue", "central", "Центральная", 500, 500, 2),
                        new EconomyMessage.MetroStationEntry("red", "park", "Парк", 750, 250, 2)));
        assertEquals(expected, EconomyProtocol.decode(EconomyProtocol.encode(expected)));
    }

    @Test
    void metroPayloadSupportsLargeButBoundedMaps() {
        List<EconomyMessage.MetroStationEntry> stations = new java.util.ArrayList<>();
        for (int i = 0; i < 256; i++) {
            stations.add(new EconomyMessage.MetroStationEntry("line", "station_" + i,
                    "Станция " + i, i * 3, i * 3, i));
        }
        EconomyMessage.MetroResponse expected = new EconomyMessage.MetroResponse(
                List.of(new EconomyMessage.MetroLineEntry("line", "Главная линия", 0x55AAFF)), stations);
        byte[] encoded = EconomyProtocol.encode(expected);
        assertTrue(encoded.length <= EconomyProtocol.MAX_MESSAGE_SIZE);
        assertEquals(expected, EconomyProtocol.decode(encoded));
    }


    @Test
    void cosmeticShopMessagesRoundTripWithTheFullCatalogue() {
        List<EconomyMessage.CosmeticEntry> items = CosmeticCatalog.all().stream()
                .map(item -> new EconomyMessage.CosmeticEntry(item.id(), item.name(), item.description(),
                        item.rarity(), item.type(), item.model(), item.price()))
                .toList();
        EconomyMessage.CosmeticsResponse response = new EconomyMessage.CosmeticsResponse(
                items, List.of("halo_snow", "cat_companion"), "halo_snow");
        assertEquals(response, EconomyProtocol.decode(EconomyProtocol.encode(response)));

        UUID playerId = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
        EconomyMessage.CosmeticPlayersResponse players = new EconomyMessage.CosmeticPlayersResponse(
                List.of(new EconomyMessage.CosmeticPlayerEntry(playerId, "fox_companion")));
        assertEquals(players, EconomyProtocol.decode(EconomyProtocol.encode(players)));

        assertEquals(new EconomyMessage.RequestCosmetics(),
                EconomyProtocol.decode(EconomyProtocol.encode(new EconomyMessage.RequestCosmetics())));
        assertEquals(new EconomyMessage.RequestCosmeticPurchase("cherry_drift"),
                EconomyProtocol.decode(EconomyProtocol.encode(new EconomyMessage.RequestCosmeticPurchase("cherry_drift"))));
        assertEquals(new EconomyMessage.RequestCosmeticEquip("cherry_drift"),
                EconomyProtocol.decode(EconomyProtocol.encode(new EconomyMessage.RequestCosmeticEquip("cherry_drift"))));
        assertEquals(new EconomyMessage.RequestCosmeticUnequip(),
                EconomyProtocol.decode(EconomyProtocol.encode(new EconomyMessage.RequestCosmeticUnequip())));
        assertEquals(new EconomyMessage.CosmeticActionResponse("PURCHASED", "cherry_drift"),
                EconomyProtocol.decode(EconomyProtocol.encode(
                        new EconomyMessage.CosmeticActionResponse("PURCHASED", "cherry_drift"))));
    }

    @Test
    void restrictedOfferMessagesRoundTrip() {
        UUID offerId = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
        UUID operationId = UUID.fromString("123e4567-e89b-12d3-a456-426614174001");
        EconomyMessage.RequestRestrictedOffers request = new EconomyMessage.RequestRestrictedOffers();
        assertEquals(request, EconomyProtocol.decode(EconomyProtocol.encode(request)));

        EconomyMessage.RestrictedOfferEntry entry = new EconomyMessage.RestrictedOfferEntry(
                offerId, "halo_snow", "Снежный нимб", "Тонкое кольцо белых мерцающих частиц над головой.",
                "COMMON", "1250.0000", 25, 4, "ACTIVE", false, null);
        EconomyMessage.RestrictedOffersResponse catalog =
                new EconomyMessage.RestrictedOffersResponse(List.of(entry));
        assertEquals(catalog, EconomyProtocol.decode(EconomyProtocol.encode(catalog)));

        EconomyMessage.RequestBuyRestrictedOffer buy =
                new EconomyMessage.RequestBuyRestrictedOffer(offerId, operationId);
        assertEquals(buy, EconomyProtocol.decode(EconomyProtocol.encode(buy)));

        EconomyMessage.RestrictedOfferPurchaseResponse purchased =
                new EconomyMessage.RestrictedOfferPurchaseResponse(
                        "SUCCESS", offerId, 5, new BigDecimal("8750.0000"));
        assertEquals(purchased, EconomyProtocol.decode(EconomyProtocol.encode(purchased)));
    }

    @Test
    void rejectsInvalidRestrictedOfferPayloads() {
        UUID id = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> new EconomyMessage.RestrictedOfferEntry(
                id, "halo_snow", "Нимб", "Описание", "COMMON", "0", 10, 0, "ACTIVE", false, null));
        assertThrows(IllegalArgumentException.class, () -> new EconomyMessage.RestrictedOfferEntry(
                id, "halo_snow", "Нимб", "Описание", "COMMON", "100", 10, 11, "ACTIVE", false, null));
        assertThrows(IllegalArgumentException.class, () -> new EconomyMessage.RestrictedOfferPurchaseResponse(
                "SUCCESS", id, null, null));
    }

    @Test
    void errorResponseRoundTrips() {
        EconomyMessage.ErrorResponse expected = new EconomyMessage.ErrorResponse("account_unavailable");
        assertEquals(expected, EconomyProtocol.decode(EconomyProtocol.encode(expected)));
    }

    @Test
    void rejectsUnsupportedProtocolVersion() {
        assertThrows(IllegalArgumentException.class, () -> EconomyProtocol.decode(new byte[]{99, 1}));
    }

    @Test
    void rejectsUnknownMessageType() {
        assertThrows(IllegalArgumentException.class, () -> EconomyProtocol.decode(new byte[]{1, 99}));
    }

    @Test
    void rejectsTrailingBytes() {
        assertThrows(IllegalArgumentException.class, () -> EconomyProtocol.decode(new byte[]{1, 1, 0}));
    }

    @Test
    void rejectsOversizedMessages() {
        assertThrows(IllegalArgumentException.class,
                () -> EconomyProtocol.decode(new byte[EconomyProtocol.MAX_MESSAGE_SIZE + 1]));
    }
}
