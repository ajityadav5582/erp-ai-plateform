package com.erp.business.finance.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record BatchReconcileRequest(
        @NotNull(message = "Account ID is required")
        Long accountId,
        @NotEmpty(message = "Lines cannot be empty")
        List<ReconcileLineRequest> lines
) {}

