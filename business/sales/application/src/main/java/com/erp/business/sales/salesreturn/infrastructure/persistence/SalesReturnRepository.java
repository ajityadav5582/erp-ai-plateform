package com.erp.business.sales.salesreturn.infrastructure.persistence;

import com.erp.business.sales.salesreturn.domain.ReturnStatus;
import com.erp.business.sales.salesreturn.domain.SalesReturn;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Persistence port for the {@link SalesReturn} aggregate.
 *
 * <p>Every finder is tenant- and company-scoped: the two ids are always the
 * leading parameters, so a query can never leak a row across a company boundary.
 */
public interface SalesReturnRepository extends JpaRepository<SalesReturn, Long> {

    Optional<SalesReturn> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    Optional<SalesReturn> findByTenantIdAndCompanyIdAndCreditNoteNumber(
            Long tenantId, Long companyId, String creditNoteNumber);

    Page<SalesReturn> findByTenantIdAndCompanyId(Long tenantId, Long companyId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM SalesReturn r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND (r.branchId IS NULL OR r.branchId = :branchId)")
    org.springframework.data.domain.Page<SalesReturn> findByTenantIdAndCompanyIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<SalesReturn> findByTenantIdAndCompanyIdAndStatus(Long tenantId, Long companyId,
                                                           ReturnStatus status, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM SalesReturn r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND r.status = :status AND (r.branchId IS NULL OR r.branchId = :branchId)")
    org.springframework.data.domain.Page<SalesReturn> findByTenantIdAndCompanyIdAndStatusAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("status") ReturnStatus status,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<SalesReturn> findByTenantIdAndCompanyIdAndInvoiceId(Long tenantId, Long companyId,
                                                              Long invoiceId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM SalesReturn r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND r.invoiceId = :invoiceId AND (r.branchId IS NULL OR r.branchId = :branchId)")
    org.springframework.data.domain.Page<SalesReturn> findByTenantIdAndCompanyIdAndInvoiceIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("invoiceId") Long invoiceId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    List<SalesReturn> findByTenantIdAndCompanyIdAndCustomerId(Long tenantId, Long companyId, Long customerId);

    List<SalesReturn> findByTenantIdAndCompanyIdAndCustomerIdAndBranchId(
            Long tenantId, Long companyId, Long customerId, Long branchId);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM SalesReturn r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND r.customerId = :customerId AND (r.branchId IS NULL OR r.branchId = :branchId)")
    java.util.List<SalesReturn> findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("customerId") Long customerId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId);

    boolean existsByTenantIdAndCompanyIdAndCreditNoteNumber(Long tenantId, Long companyId, String creditNoteNumber);

    boolean existsByTenantIdAndCompanyIdAndInvoiceIdAndStatusNot(
            Long tenantId, Long companyId, Long invoiceId, ReturnStatus status);

    @Query("SELECT r FROM SalesReturn r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND LOWER(r.creditNoteNumber) LIKE LOWER(CONCAT('%', :term, '%'))")
    Page<SalesReturn> searchByNumber(@Param("tenantId") Long tenantId,
                                     @Param("companyId") Long companyId,
                                     @Param("term") String term,
                                     Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT r FROM SalesReturn r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND LOWER(r.creditNoteNumber) LIKE LOWER(CONCAT('%', :term, '%')) "
            + "AND (r.branchId IS NULL OR r.branchId = :branchId)")
    org.springframework.data.domain.Page<SalesReturn> searchByNumberAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("term") String term,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    /**
     * Sums posted credit notes in a period for the sales register / VAT return.
     * Returns {@code [net, vat, count]}.
     */
    @Query("SELECT COALESCE(SUM(r.subtotalAmount), 0), COALESCE(SUM(r.vatAmount), 0), COUNT(r) "
            + "FROM SalesReturn r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND r.status = :status AND (:fiscalYearId IS NULL OR r.fiscalYearId = :fiscalYearId) AND r.returnDate BETWEEN :from AND :to")
    Object[] sumRegister(@Param("tenantId") Long tenantId,
                         @Param("companyId") Long companyId,
                         @Param("status") ReturnStatus status,
                         @Param("fiscalYearId") Long fiscalYearId,
                         @Param("from") java.time.LocalDate from,
                         @Param("to") java.time.LocalDate to);

    @org.springframework.data.jpa.repository.Query(
            "SELECT COALESCE(SUM(r.subtotalAmount), 0), COALESCE(SUM(r.vatAmount), 0), COUNT(r) "
            + "FROM SalesReturn r WHERE r.tenantId = :tenantId AND r.companyId = :companyId "
            + "AND r.status = :status AND (:fiscalYearId IS NULL OR r.fiscalYearId = :fiscalYearId) AND r.returnDate BETWEEN :from AND :to "
            + "AND r.branchId = :branchId")
    Object[] sumRegisterByBranchOrNull(@Param("tenantId") Long tenantId,
                                     @Param("companyId") Long companyId,
                                     @Param("status") ReturnStatus status,
                                     @Param("fiscalYearId") Long fiscalYearId,
                                     @Param("from") java.time.LocalDate from,
                                     @Param("to") java.time.LocalDate to,
                                     @Param("branchId") Long branchId);

    java.util.List<SalesReturn> findByTenantIdAndCompanyIdAndCbmsSyncedFalse(Long tenantId, Long companyId);

    java.util.List<SalesReturn> findByCbmsSyncedFalseAndStatus(ReturnStatus status);
}
