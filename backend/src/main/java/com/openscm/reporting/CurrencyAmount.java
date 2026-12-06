package com.openscm.reporting;

import java.math.BigDecimal;

/** Sum of purchase order amounts in one currency. Amounts in different currencies are never added up. */
public record CurrencyAmount(String currency, BigDecimal amount) {
}
