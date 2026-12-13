package com.erp.business.finance.infrastructure.persistence;

import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherStatus;
import com.erp.business.finance.domain.JournalVoucherType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;

@Repository
public interface JournalVoucherRepository extends JpaRepository<JournalVoucher, Long> {

    Optional<JournalVoucher> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    Optional<JournalVoucher> findByTenantIdAndCompanyIdAndVoucherNumber(Long tenantId, Long companyId, String voucherNumber);

    Optional<JournalVoucher> findFirstByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
            Long tenantId, Long companyId, String sourceModule, String sourceReference, JournalVoucherStatus status);

    boolean existsByTenantIdAndCompanyIdAndSourceModuleAndSourceReferenceAndStatusNot(
            Long tenantId, Long companyId, String sourceModule, String sourceReference, JournalVoucherStatus status);

    long countByTenantIdAndCompanyIdAndFiscalYearIdAndStatus(
            Long tenantId, Long companyId, Long fiscalYearId, JournalVoucherStatus status);

    @Query("""
        SELECT v FROM JournalVoucher v
        WHERE v.tenantId = :tenantId
          AND v.companyId = :companyId
          AND (:voucherType IS NULL OR v.voucherType = :voucherType)
          AND (:status IS NULL OR v.status = :status)
          AND (:fromDate IS NULL OR v.voucherDate >= :fromDate)
          AND (:toDate IS NULL OR v.voucherDate <= :toDate)
          AND (:sourceModule IS NULL OR v.sourceModule = :sourceModule)
        ORDER BY v.voucherDate DESC, v.id DESC
    """)
    Page<JournalVoucher> findInScope(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("voucherType") JournalVoucherType voucherType,
            @Param("status") JournalVoucherStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("sourceModule") String sourceModule,
            Pageable pageable
    );

    @Query("""
        SELECT v FROM JournalVoucher v
        WHERE v.tenantId = :tenantId AND v.companyId = :companyId
          AND (:voucherType IS NULL OR v.voucherType = :voucherType)
          AND (:status IS NULL OR v.status = :status)
          AND (:fromDate IS NULL OR v.voucherDate >= :fromDate)
          AND (:toDate IS NULL OR v.voucherDate <= :toDate)
          AND (:sourceModule IS NULL OR v.sourceModule = :sourceModule)
          AND (v.branchId IS NULL OR v.branchId = :branchId)
        ORDER BY v.voucherDate DESC, v.id DESC
    """)
    Page<JournalVoucher> findInScopeByBranchOrNull(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("voucherType") JournalVoucherType voucherType,
            @Param("status") JournalVoucherStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("sourceModule") String sourceModule,
            @Param("branchId") Long branchId,
            Pageable pageable
    );
}

