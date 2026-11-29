package com.erp.business.finance.dto;

import com.erp.business.finance.domain.AccountClassification;
import com.erp.business.finance.domain.AccountRootType;
import java.math.BigDecimal;

public record AccountResponse(
        Long id,
        Long accountGroupId,
        String accountGroupName,
        Long branchId,
        String code,
        String name,
        String nameNepali,
        AccountRootType rootType,
        AccountClassification classification,
        Boolean isBankOrCash,
        Boolean isReconciliation,
        String currency,
        Boolean isSystemAccount,
        Boolean isActive,
        BigDecimal openingBalance
) {
    public AccountResponse(
            Long id,
            Long accountGroupId,
            String accountGroupName,
            Long branchId,
            String code,
            String name,
            String nameNepali,
            AccountRootType rootType,
            Boolean isBankOrCash,
            Boolean isReconciliation,
            String currency,
            Boolean isSystemAccount,
            Boolean isActive,
            BigDecimal openingBalance
    ) {
        this(id, accountGroupId, accountGroupName, branchId, code, name, nameNepali,
                rootType, null, isBankOrCash, isReconciliation, currency, isSystemAccount, isActive, openingBalance);
    }

    public AccountResponse(
            Long id,
            Long accountGroupId,
            String accountGroupName,
            String code,
            String name,
            String nameNepali,
            AccountRootType rootType,
            Boolean isBankOrCash,
            Boolean isReconciliation,
            String currency,
            Boolean isSystemAccount,
            Boolean isActive,
            BigDecimal openingBalance
    ) {
        this(id, accountGroupId, accountGroupName, null, code, name, nameNepali,
                rootType, null, isBankOrCash, isReconciliation, currency, isSystemAccount, isActive, openingBalance);
    }

    public Boolean isBankAccount() {
        return classification == AccountClassification.BANK || (Boolean.TRUE.equals(isBankOrCash) && classification != AccountClassification.CASH);
    }

    public Boolean isCashAccount() {
        return classification == AccountClassification.CASH;
    }

    public Long groupId() {
        return accountGroupId;
    }

    public String groupName() {
        return accountGroupName;
    }
}
