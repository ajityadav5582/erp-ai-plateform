package com.erp.business.pos.poscompanyconfig.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Request body for creating/updating a company's POS configuration.
 */
public record PosCompanyConfigRequest(
        @Size(max = 500, message = "Enabled payment methods string cannot exceed 500 characters")
        String enabledPaymentMethods,

        Boolean cashRounding,

        @DecimalMin(value = "0.00", message = "Service charge percent must be at least 0.00")
        @DecimalMax(value = "100.00", message = "Service charge percent cannot exceed 100.00")
        @Digits(integer = 3, fraction = 2, message = "Service charge percent must have at most 3 integer digits and 2 decimals")
        BigDecimal serviceChargePercent,

        @Pattern(regexp = "^(NONE|ADD_TO_BILL|SEPARATE)?$", message = "Tip handling must be NONE, ADD_TO_BILL, or SEPARATE")
        @Size(max = 20)
        String tipHandling,

        Long defaultRegisterId,
        Long defaultWarehouseId,
        Long priceListId,
        String restaurantSettings
) {
}
