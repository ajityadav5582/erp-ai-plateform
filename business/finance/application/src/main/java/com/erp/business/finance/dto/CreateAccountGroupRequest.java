package com.erp.business.finance.dto;

import com.erp.business.finance.domain.AccountRootType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateAccountGroupRequest(
        @NotBlank(message = "Account group code is required")
        String code,
        @NotBlank(message = "Account group name is required")
        String name,
        String nameNepali,
        @NotNull(message = "Root type is required")
        AccountRootType rootType,
        Long parentId,
        Integer displayOrder
) {}

