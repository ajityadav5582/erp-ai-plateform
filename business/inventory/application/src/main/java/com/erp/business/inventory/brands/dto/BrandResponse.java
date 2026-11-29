package com.erp.business.inventory.brands.dto;

import java.time.Instant;

public record BrandResponse(
        Long id,
        Long tenantId,
        Long companyId,
        String name,
        String code,
        String description,
        Boolean isActive,
        Instant createdAt,
        Instant updatedAt
) {
}

