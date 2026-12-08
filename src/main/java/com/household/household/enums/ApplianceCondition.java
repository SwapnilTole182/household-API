package com.household.household.enums;

import java.math.BigDecimal;

public enum
ApplianceCondition {
    GOOD(BigDecimal.ONE, BigDecimal.ONE),
    FAIR(new BigDecimal("0.75"), new BigDecimal("0.85")),
    POOR(new BigDecimal("0.40"), new BigDecimal("0.50"));

    private final BigDecimal minMultiplier;
    private final BigDecimal maxMultiplier;

    ApplianceCondition(BigDecimal minMultiplier, BigDecimal maxMultiplier) {
        this.minMultiplier = minMultiplier;
        this.maxMultiplier = maxMultiplier;
    }

    public BigDecimal getMinMultiplier() {
        return minMultiplier;
    }

    public BigDecimal getMaxMultiplier() {
        return maxMultiplier;
    }
}
