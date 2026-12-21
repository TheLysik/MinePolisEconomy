package ru.minepolis.common.cosmetics;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AccessoryCatalogTest {
    @Test
    void catalogContainsExactlySeventyUniqueAccessories() {
        assertEquals(70, AccessoryCatalog.size());

        Set<String> ids = new HashSet<>();
        for (AccessoryDefinition item : AccessoryCatalog.all()) {
            assertTrue(ids.add(item.id()), "Duplicate id: " + item.id());
            assertSame(item, AccessoryCatalog.find(item.id()).orElseThrow());
        }
    }

    @Test
    void rarityPricesAreStable() {
        assertEquals(100, AccessoryRarity.COMMON.price());
        assertEquals(350, AccessoryRarity.RARE.price());
        assertEquals(900, AccessoryRarity.EPIC.price());
        assertEquals(2_500, AccessoryRarity.LEGENDARY.price());
    }

    @Test
    void equippingAnotherAccessoryReplacesThePreviousOne() {
        AccessoryLoadout first = AccessoryLoadout.empty().equip("soft_aura");
        AccessoryLoadout second = first.equip("baby_dragon");

        assertEquals("soft_aura", first.equippedAccessoryId().orElseThrow());
        assertEquals("baby_dragon", second.equippedAccessoryId().orElseThrow());
    }

    @Test
    void emptyLoadoutCanBeUnequippedAndUnknownIdsAreRejected() {
        assertTrue(AccessoryLoadout.empty().unequip().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> AccessoryLoadout.of("not_real"));
    }
}
