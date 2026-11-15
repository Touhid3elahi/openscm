package com.openscm.purchasing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Locale;

/** Currency decimal-scale rules for monetary amount calculations. */
final class CurrencyScale {

    private CurrencyScale() {
    }

    static int of(String currency) {
        if (currency == null || currency.isBlank()) {
            return 0;
        }
        String code = currency.trim().toUpperCase(Locale.ROOT);
        return switch (code) {
            case "JPY" -> 0;
            case "USD", "EUR" -> 2;
            default -> {
                try {
                    int digits = Currency.getInstance(code).getDefaultFractionDigits();
                    yield Math.max(digits, 0);
                } catch (IllegalArgumentException ex) {
                    yield 2;
                }
            }
        };
    }

    static BigDecimal round(BigDecimal amount, String currency) {
        return amount.setScale(of(currency), RoundingMode.HALF_UP);
    }
}
