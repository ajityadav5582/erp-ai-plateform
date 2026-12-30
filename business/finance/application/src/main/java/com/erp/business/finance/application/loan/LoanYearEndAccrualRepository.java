package com.erp.business.finance.application.loan;

import com.erp.business.finance.domain.loan.LoanYearEndAccrual;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LoanYearEndAccrualRepository extends JpaRepository<LoanYearEndAccrual, Long> {

    boolean existsByTenantIdAndCompanyIdAndLoanId(
            Long tenantId, Long companyId, Long loanId);

    boolean existsByTenantIdAndCompanyIdAndLoanIdAndFiscalYearId(
            Long tenantId, Long companyId, Long loanId, Long fiscalYearId);

    Optional<LoanYearEndAccrual> findByTenantIdAndCompanyIdAndLoanIdAndFiscalYearId(
            Long tenantId, Long companyId, Long loanId, Long fiscalYearId);

    List<LoanYearEndAccrual> findByTenantIdAndCompanyIdAndFiscalYearId(
            Long tenantId, Long companyId, Long fiscalYearId);
}
