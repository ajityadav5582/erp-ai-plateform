package com.erp.business.finance.application.loan;

import com.erp.business.finance.domain.loan.LoanPayment;
import com.erp.business.finance.domain.loan.LoanPaymentStatus;
import com.erp.business.finance.domain.loan.LoanPaymentType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LoanPaymentRepository extends JpaRepository<LoanPayment, Long> {

    Optional<LoanPayment> findByTenantIdAndCompanyIdAndLoanIdAndId(
            Long tenantId, Long companyId, Long loanId, Long id);

    List<LoanPayment> findByTenantIdAndCompanyIdAndLoanIdOrderByPaymentDateDescIdDesc(
            Long tenantId, Long companyId, Long loanId);

    List<LoanPayment> findByTenantIdAndCompanyIdAndLoanIdOrderByPaymentDateAscIdAsc(
            Long tenantId, Long companyId, Long loanId);

    long countByTenantIdAndCompanyIdAndLoanIdAndPaymentTypeAndStatus(
            Long tenantId, Long companyId, Long loanId, LoanPaymentType paymentType, LoanPaymentStatus status);

    boolean existsByTenantIdAndCompanyIdAndLoanIdAndStatus(
            Long tenantId, Long companyId, Long loanId, LoanPaymentStatus status);
}

