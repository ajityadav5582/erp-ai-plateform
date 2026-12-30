package com.erp.business.finance.application.loan;

import com.erp.business.finance.domain.loan.LoanStatus;
import com.erp.platform.shared.finance.ActiveLoanPurchaseBillCheckPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ActiveLoanPurchaseBillCheckAdapter implements ActiveLoanPurchaseBillCheckPort {

    private final LoanRepository loanRepository;

    @Override
    public boolean hasActiveLoanForPurchaseBill(Long tenantId, Long companyId, Long purchaseBillId) {
        if (tenantId == null || companyId == null || purchaseBillId == null) {
            return false;
        }
        return loanRepository.existsByTenantIdAndCompanyIdAndLinkedPurchaseBillIdAndStatus(
                tenantId, companyId, purchaseBillId, LoanStatus.ACTIVE);
    }
}
