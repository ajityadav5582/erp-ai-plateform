package com.erp.business.inventory.warehouse.dto;

import com.erp.business.inventory.domain.WarehouseType;

/**
 * Active warehouse lookup entry enriched with owning branch code and name
 * for cross-branch stock transfer destination selection.
 */
public record TransferDestinationWarehouseResponse(
        Long id,
        Long tenantId,
        Long companyId,
        String code,
        String name,
        WarehouseType type,
        Long branchId,
        String branchCode,
        String branchName,
        Boolean isActive,
        Boolean isDefault
) {
}
