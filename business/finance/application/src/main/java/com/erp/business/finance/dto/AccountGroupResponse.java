package com.erp.business.finance.dto;

import com.erp.business.finance.domain.AccountRootType;
import java.util.List;

public record AccountGroupResponse(
        Long id,
        String code,
        String name,
        String nameNepali,
        AccountRootType rootType,
        Long parentId,
        String parentName,
        Integer displayOrder,
        Boolean isActive,
        List<AccountGroupResponse> subgroups,
        List<AccountResponse> accounts
) {}

