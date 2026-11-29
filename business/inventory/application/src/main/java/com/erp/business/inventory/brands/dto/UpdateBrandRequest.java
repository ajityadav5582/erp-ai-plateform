package com.erp.business.inventory.brands.dto;

import jakarta.validation.constraints.Size;

public record UpdateBrandRequest(
        @Size(max = 100, message = "Brand name must not exceed 100 characters")
        String name,

        @Size(max = 50, message = "Brand code must not exceed 50 characters")
        String code,

        String description,

        Boolean isActive
) {
}

