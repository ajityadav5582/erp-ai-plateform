package com.erp.business.inventory.transfer.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;

public record CreateStockTransferRequest(
        LocalDate transferDate,
        @NotNull(message = "Source warehouse is required")
        Long sourceWarehouseId,
        @NotNull(message = "Destination warehouse is required")
        Long destinationWarehouseId,
        String vehicleNumber,
        String driverName,
        String driverPhone,
        String notes,
        @NotEmpty(message = "Transfer lines cannot be empty")
        @Valid
        List<StockTransferLineRequest> lines
) {}

