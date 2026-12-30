package com.erp.business.finance.application.loan;

import com.erp.business.finance.domain.loan.Loan;
import com.erp.business.finance.domain.loan.LoanStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LoanRepository extends JpaRepository<Loan, Long> {

    Optional<Loan> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    boolean existsByTenantIdAndCompanyIdAndLoanNumber(Long tenantId, Long companyId, String loanNumber);

    boolean existsByTenantIdAndCompanyIdAndLinkedPurchaseBillIdAndStatus(
            Long tenantId, Long companyId, Long linkedPurchaseBillId, LoanStatus status);

    List<Loan> findByTenantIdAndCompanyIdOrderByDisbursementDateDescIdDesc(Long tenantId, Long companyId);

    List<Loan> findByTenantIdAndCompanyIdAndBranchIdOrderByDisbursementDateDescIdDesc(
            Long tenantId, Long companyId, Long branchId);
}

