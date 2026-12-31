package com.erp.business.hr.infrastructure.persistence.repository;

import com.erp.business.hr.infrastructure.persistence.entity.PayrollLoanInstallmentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PayrollLoanInstallmentJpaRepository extends JpaRepository<PayrollLoanInstallmentEntity, Long> {

    List<PayrollLoanInstallmentEntity> findAllByTenantIdAndCompanyIdAndLoanIdOrderByInstallmentNoAsc(
            Long tenantId, Long companyId, Long loanId);

    List<PayrollLoanInstallmentEntity> findAllByTenantIdAndCompanyIdAndLoanIdInOrderByInstallmentNoAsc(
            Long tenantId, Long companyId, Collection<Long> loanIds);

    Optional<PayrollLoanInstallmentEntity> findByTenantIdAndCompanyIdAndLoanIdAndId(
            Long tenantId, Long companyId, Long loanId, Long id);

    @Query("""
            SELECT i FROM PayrollLoanInstallmentEntity i
            JOIN PayrollLoanEntity l ON i.loanId = l.id
            WHERE i.tenantId = :tenantId
              AND i.companyId = :companyId
              AND l.tenantId = :tenantId
              AND l.companyId = :companyId
              AND l.employeeId = :employeeId
              AND l.status = 'DISBURSED'
              AND l.outstandingBalance > 0
              AND i.status = 'PENDING'
              AND (i.dueBsYear < :bsYear OR (i.dueBsYear = :bsYear AND i.dueBsMonth <= :bsMonth))
            ORDER BY i.dueBsYear ASC, i.dueBsMonth ASC, i.installmentNo ASC
            """)
    List<PayrollLoanInstallmentEntity> findDuePendingInstallmentsForEmployee(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("employeeId") Long employeeId,
            @Param("bsYear") int bsYear,
            @Param("bsMonth") int bsMonth
    );
}
