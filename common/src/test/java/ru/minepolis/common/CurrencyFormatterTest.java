package ru.minepolis.common;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CurrencyFormatterTest {

    @Test
    void formatsIntegerAmountsUsingRequestedRussianForms() {
        assertForm("1", "Аркон");
        assertForm("2", "Аркона");
        assertForm("3", "Аркона");
        assertForm("4", "Аркона");
        assertForm("5", "Аркон");
        assertForm("11", "Аркон");
        assertForm("14", "Аркон");
        assertForm("21", "Аркон");
        assertForm("24", "Аркона");
        assertForm("100", "Аркон");
        assertForm("200", "Аркон");
        assertForm("783", "Аркона");
    }

    @Test
    void fractionalAmountsUseGenitiveSingularForm() {
        assertForm("1.50", "Аркона");
        assertForm("100.25", "Аркона");
    }

    @Test
    void leavesOtherConfiguredCurrencyNamesUnchanged() {
        assertEquals("Кредиты",
                CurrencyFormatter.formatName(new BigDecimal("3"), "Кредиты"));
    }

    private static void assertForm(String amount, String expected) {
        assertEquals(expected, CurrencyFormatter.formatName(
                new BigDecimal(amount), "Арконы"));
    }
}
