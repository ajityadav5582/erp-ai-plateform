package com.erp.business.finance.asset.dto;

import com.erp.business.finance.domain.BookDepreciationMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record UpdateFixedAssetRequest(
        @Size(max = 255) String name,
        String description,
        LocalDate inUseDate,
        BookDepreciationMethod bookDepreciationMethod,
        @DecimalMin(value = "0.00", message = "Book depreciation rate cannot be negative") BigDecimal bookDepreciationRate,
        @DecimalMin(value = "0.00", message = "Salvage value cannot be negative") BigDecimal salvageValue,
        Integer usefulLifeYears
) {}
