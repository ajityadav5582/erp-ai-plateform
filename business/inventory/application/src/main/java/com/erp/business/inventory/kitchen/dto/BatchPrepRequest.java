package com.erp.business.inventory.kitchen.dto;
public record BatchPrepRequest(Long branchId, Long warehouseId, Long fiscalYearId, java.time.Instant prepDate, Long finishedItemId, java.math.BigDecimal producedQty, Long unitId, String notes) {}
