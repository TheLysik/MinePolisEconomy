package ru.minepolis.common;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CosmeticsProtocolTest {
    @Test
    void collectionRoundTripsWithSingleEquippedItem() {
        EconomyMessage message = new EconomyMessage.CosmeticsCollectionResponse(List.of(
                new EconomyMessage.CosmeticEntry("soft_aura", true, false),
                new EconomyMessage.CosmeticEntry("baby_dragon", true, true),
                new EconomyMessage.CosmeticEntry("heaven_wings", false, false)
        ));
        assertEquals(message, EconomyProtocol.decode(EconomyProtocol.encode(message)));
    }

    @Test
    void purchaseAndEquipMessagesRoundTrip() {
        List<EconomyMessage> messages = List.of(
                new EconomyMessage.RequestCosmeticsCollection(),
                new EconomyMessage.RequestCosmeticPurchase("soft_aura"),
                new EconomyMessage.CosmeticPurchaseResponse("SUCCESS", "soft_aura", new BigDecimal("1250.00")),
                new EconomyMessage.RequestEquipCosmetic("baby_dragon"),
                new EconomyMessage.RequestUnequipCosmetic(),
                new EconomyMessage.CosmeticEquipResponse("SUCCESS", null)
        );
        for (EconomyMessage message : messages) {
            assertEquals(message, EconomyProtocol.decode(EconomyProtocol.encode(message)));
        }
    }

    @Test
    void equippedPlayerStateRoundTripsIncludingUnequip() {
        var playerId = java.util.UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
        List<EconomyMessage> messages = List.of(
                new EconomyMessage.CosmeticPlayerState(playerId, "baby_dragon"),
                new EconomyMessage.CosmeticPlayerState(playerId, null)
        );
        for (EconomyMessage message : messages) {
            assertEquals(message, EconomyProtocol.decode(EconomyProtocol.encode(message)));
        }
    }

    @Test
    void collectionRejectsMoreThanOneEquippedItem() {
        assertThrows(IllegalArgumentException.class, () -> new EconomyMessage.CosmeticsCollectionResponse(List.of(
                new EconomyMessage.CosmeticEntry("soft_aura", true, true),
                new EconomyMessage.CosmeticEntry("baby_dragon", true, true)
        )));
    }

    @Test
    void collectionRejectsMoreThanSeventyEntries() {
        List<EconomyMessage.CosmeticEntry> tooMany = java.util.stream.IntStream.range(0, 71)
                .mapToObj(index -> new EconomyMessage.CosmeticEntry("item_" + index, false, false))
                .toList();
        assertThrows(IllegalArgumentException.class,
                () -> new EconomyMessage.CosmeticsCollectionResponse(tooMany));
    }
}
