package com.erp.business.finance.asset.dto;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

public record DisposeFixedAssetRequest(
        @NotNull(message = "Disposal date is required")
        LocalDate disposalDate,
        BigDecimal disposalProceeds,
        String notes
) {}

