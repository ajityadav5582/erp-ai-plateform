package com.erp.business.finance.dto;

import com.erp.business.finance.domain.AccountClassification;

public record UpdateAccountRequest(
        String name,
        String nameNepali,
        AccountClassification classification,
        Boolean isBankOrCash,
        Boolean isReconciliation,
        Boolean isActive
) {
    public UpdateAccountRequest(String name, String nameNepali, Boolean isBankOrCash, Boolean isReconciliation, Boolean isActive) {
        this(name, nameNepali, null, isBankOrCash, isReconciliation, isActive);
    }
}
