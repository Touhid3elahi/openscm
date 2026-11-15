package com.openscm.purchasing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class CurrencyScaleTests {

    @Test
    void usesZeroDecimalsForJpyAndRoundsHalfUp() {
        assertEquals(0, CurrencyScale.of("JPY"));
        assertEquals(new BigDecimal("126"), CurrencyScale.round(new BigDecimal("125.5"), "JPY"));
        assertEquals(new BigDecimal("125"), CurrencyScale.round(new BigDecimal("125.49"), "JPY"));
        // 0.5 * 3 = 1.5 -> 2 (HALF_UP)
        assertEquals(new BigDecimal("2"), CurrencyScale.round(new BigDecimal("0.5").multiply(new BigDecimal("3")), "JPY"));
    }

    @Test
    void usesTwoDecimalsForUsdAndEurAndRoundsHalfUp() {
        assertEquals(2, CurrencyScale.of("USD"));
        assertEquals(2, CurrencyScale.of("EUR"));
        assertEquals(new BigDecimal("10.01"), CurrencyScale.round(new BigDecimal("10.005"), "USD"));
        assertEquals(new BigDecimal("10.00"), CurrencyScale.round(new BigDecimal("10.004"), "USD"));
        assertEquals(new BigDecimal("12.35"), CurrencyScale.round(new BigDecimal("12.345"), "EUR"));
    }
}
