package com.erp.business.finance.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record ReconcileLineRequest(
        @NotNull(message = "Line ID is required")
        Long lineId,
        LocalDate clearedDate,
        String bankReference
) {}

