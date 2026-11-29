package com.erp.business.finance.dto;

import com.erp.business.finance.domain.AccountClassification;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record CreateAccountRequest(
        Long accountGroupId,
        Long groupId,
        Long branchId,
        @NotBlank(message = "Account code is required (खाता कोड अनिवार्य छ)")
        @Pattern(regexp = "^[A-Za-z0-9._-]+$", message = "Account code can only contain letters, numbers, dots, hyphens, and underscores")
        String code,
        @NotBlank(message = "Account name is required (खाताको नाम अनिवार्य छ)")
        String name,
        String nameNepali,
        AccountClassification classification,
        Boolean isBankOrCash,
        Boolean isReconciliation,
        String currency
) {
    public CreateAccountRequest(Long accountGroupId, Long groupId, Long branchId, String code, String name, String nameNepali,
                                Boolean isBankOrCash, Boolean isReconciliation, String currency) {
        this(accountGroupId, groupId, branchId, code, name, nameNepali, null, isBankOrCash, isReconciliation, currency);
    }

    public CreateAccountRequest(Long accountGroupId, String code, String name, String nameNepali,
                                Boolean isBankOrCash, Boolean isReconciliation, String currency) {
        this(accountGroupId, null, null, code, name, nameNepali, null, isBankOrCash, isReconciliation, currency);
    }

    public CreateAccountRequest(Long accountGroupId, Long groupId, String code, String name, String nameNepali,
                                Boolean isBankOrCash, Boolean isReconciliation, String currency) {
        this(accountGroupId, groupId, null, code, name, nameNepali, null, isBankOrCash, isReconciliation, currency);
    }

    public Long resolveGroupId() {
        return accountGroupId != null ? accountGroupId : groupId;
    }
}
