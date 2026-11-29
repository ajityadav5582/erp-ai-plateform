package com.erp.business.finance.domain;

import java.math.BigDecimal;

/**
 * Nepal Income Tax Act 2058, Schedule 2 Depreciable Asset Pools (Blocks A - E).
 */
public enum DepreciationPool {
    BLOCK_A("Block A: Buildings & Permanent Structures", new BigDecimal("0.0500"), true),
    BLOCK_B("Block B: Office Equipment, Furniture, Fixtures & Computers", new BigDecimal("0.2500"), true),
    BLOCK_C("Block C: Automobiles, Buses & Minibuses", new BigDecimal("0.2000"), true),
    BLOCK_D("Block D: Plant, Machinery & Construction Equipment", new BigDecimal("0.1500"), true),
    BLOCK_E("Block E: Intangible Assets (Straight-line over Useful Life)", BigDecimal.ZERO, false);

    private final String description;
    private final BigDecimal defaultRate;
    private final boolean diminishingBalance;

    DepreciationPool(String description, BigDecimal defaultRate, boolean diminishingBalance) {
        this.description = description;
        this.defaultRate = defaultRate;
        this.diminishingBalance = diminishingBalance;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getDefaultRate() {
        return defaultRate;
    }

    public boolean isDiminishingBalance() {
        return diminishingBalance;
    }
}

