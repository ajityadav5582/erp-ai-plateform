package com.erp.business.inventory.transfer.dto;

import com.erp.business.inventory.domain.StockTransferStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record StockTransferResponse(
        Long id,
        String transferNumber,
        LocalDate transferDate,
        Long sourceWarehouseId,
        String sourceWarehouseName,
        String sourceWarehouseCode,
        Long sourceBranchId,
        String sourceBranchName,
        String sourceBranchCode,
        Long destinationWarehouseId,
        String destinationWarehouseName,
        String destinationWarehouseCode,
        Long destinationBranchId,
        String destinationBranchName,
        String destinationBranchCode,
        StockTransferStatus status,
        Instant dispatchedAt,
        String dispatchedBy,
        Instant receivedAt,
        String receivedBy,
        Instant cancelledAt,
        String cancelledBy,
        String cancellationReason,
        String vehicleNumber,
        String driverName,
        String driverPhone,
        String notes,
        List<StockTransferLineResponse> lines,
        Instant createdAt
) {}

