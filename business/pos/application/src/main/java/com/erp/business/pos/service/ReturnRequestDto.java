package com.erp.business.pos.service;

import java.math.BigDecimal;
import java.util.List;

public record ReturnRequestDto(
        String reason,
        List<ReturnLineRequest> lines
) {
    public ReturnRequestDto(String reason) {
        this(reason, null);
    }

    public record ReturnLineRequest(
            Long itemId,
            BigDecimal quantity
    ) {
    }
}
