package com.erp.business.finance.application.loan;

import com.erp.business.finance.domain.loan.LoanRateHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface LoanRateHistoryRepository extends JpaRepository<LoanRateHistory, Long> {

    List<LoanRateHistory> findByTenantIdAndCompanyIdAndLoanIdOrderByEffectiveDateAscIdAsc(
            Long tenantId, Long companyId, Long loanId);
}
