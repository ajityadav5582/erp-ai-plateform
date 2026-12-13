package com.erp.business.inventory.kitchen.dto;
public record WastageRequest(Long branchId, Long warehouseId, Long fiscalYearId, java.time.Instant wastageDate, String reason, String notes, java.util.List<WastageLineRequest> lines) {}
