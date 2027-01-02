package com.erp.business.sales.invoice.infrastructure.persistence;

import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Persistence port for the {@link SalesInvoice} aggregate.
 *
 * <p>Every finder is tenant- and company-scoped: the two ids are always the
 * leading parameters, so a query can never leak a row across a company boundary.
 */
public interface SalesInvoiceRepository extends JpaRepository<SalesInvoice, Long> {

    Optional<SalesInvoice> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM SalesInvoice i WHERE i.tenantId = :tenantId AND i.companyId = :companyId AND i.id = :id")
    Optional<SalesInvoice> findByTenantIdAndCompanyIdAndIdForUpdate(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("id") Long id);

    Optional<SalesInvoice> findByTenantIdAndCompanyIdAndPosTransactionId(Long tenantId, Long companyId, Long posTransactionId);

    Optional<SalesInvoice> findByTenantIdAndCompanyIdAndInvoiceNumber(
            Long tenantId, Long companyId, String invoiceNumber);

    Optional<SalesInvoice> findFirstByTenantIdAndCompanyIdAndBranchIdAndNotesContainingAndStatusNot(
            Long tenantId, Long companyId, Long branchId, String notesMarker, SalesInvoiceStatus excludedStatus);

    List<SalesInvoice> findByTenantIdAndCompanyIdAndSalesOrderId(
            Long tenantId, Long companyId, Long salesOrderId);

    Optional<SalesInvoice> findFirstByTenantIdAndCompanyIdAndSalesOrderIdOrderByInvoiceDateDesc(
            Long tenantId, Long companyId, Long salesOrderId);

    Page<SalesInvoice> findByTenantIdAndCompanyId(Long tenantId, Long companyId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT i FROM SalesInvoice i WHERE i.tenantId = :tenantId AND i.companyId = :companyId "
            + "AND (i.branchId IS NULL OR i.branchId = :branchId)")
    org.springframework.data.domain.Page<SalesInvoice> findByTenantIdAndCompanyIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<SalesInvoice> findByTenantIdAndCompanyIdAndStatus(Long tenantId, Long companyId,
                                                            SalesInvoiceStatus status, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT i FROM SalesInvoice i WHERE i.tenantId = :tenantId AND i.companyId = :companyId "
            + "AND i.status = :status AND (i.branchId IS NULL OR i.branchId = :branchId)")
    org.springframework.data.domain.Page<SalesInvoice> findByTenantIdAndCompanyIdAndStatusAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("status") SalesInvoiceStatus status,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<SalesInvoice> findByTenantIdAndCompanyIdAndCustomerId(Long tenantId, Long companyId,
                                                                Long customerId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT i FROM SalesInvoice i WHERE i.tenantId = :tenantId AND i.companyId = :companyId "
            + "AND i.customerId = :customerId AND (i.branchId IS NULL OR i.branchId = :branchId)")
    org.springframework.data.domain.Page<SalesInvoice> findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("customerId") Long customerId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    List<SalesInvoice> findByTenantIdAndCompanyIdAndCustomerId(Long tenantId, Long companyId, Long customerId);

    @org.springframework.data.jpa.repository.Query(
            "SELECT i FROM SalesInvoice i WHERE i.tenantId = :tenantId AND i.companyId = :companyId "
            + "AND i.customerId = :customerId AND (i.branchId IS NULL OR i.branchId = :branchId)")
    java.util.List<SalesInvoice> findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("customerId") Long customerId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId);

    /** Invoices still owing money, for the receivables ageing / collection view. */
    List<SalesInvoice> findByTenantIdAndCompanyIdAndStatusInAndBalanceAmountGreaterThanOrderByIdDesc(
            Long tenantId, Long companyId, List<SalesInvoiceStatus> statuses,
            java.math.BigDecimal balanceThreshold);

    @org.springframework.data.jpa.repository.Query(
            "SELECT i FROM SalesInvoice i WHERE i.tenantId = :tenantId AND i.companyId = :companyId "
            + "AND i.status IN :statuses AND i.balanceAmount > :balanceThreshold "
            + "AND (i.branchId IS NULL OR i.branchId = :branchId) ORDER BY i.id DESC")
    List<SalesInvoice> findByTenantIdAndCompanyIdAndStatusInAndBalanceAmountGreaterThanAndBranchOrNullOrderByIdDesc(
            Long tenantId, Long companyId, List<SalesInvoiceStatus> statuses,
            java.math.BigDecimal balanceThreshold, Long branchId);

    boolean existsByTenantIdAndCompanyIdAndInvoiceNumber(Long tenantId, Long companyId, String invoiceNumber);

    @Query("SELECT DISTINCT i.salesOrderId FROM SalesInvoice i WHERE i.tenantId = :tenantId AND i.companyId = :companyId AND i.status != 'CANCELLED'")
    List<Long> findInvoicedSalesOrderIds(@Param("tenantId") Long tenantId, @Param("companyId") Long companyId);

    @Query("SELECT DISTINCT i.salesOrderId FROM SalesInvoice i WHERE i.tenantId = :tenantId AND i.companyId = :companyId "
            + "AND i.status != 'CANCELLED' AND (i.branchId IS NULL OR i.branchId = :branchId)")
    List<Long> findInvoicedSalesOrderIdsByBranch(@Param("tenantId") Long tenantId,
                                                 @Param("companyId") Long companyId,
                                                 @Param("branchId") Long branchId);

    @Query("SELECT i FROM SalesInvoice i WHERE i.tenantId = :tenantId AND i.companyId = :companyId "
            + "AND LOWER(i.invoiceNumber) LIKE LOWER(CONCAT('%', :term, '%'))")
    Page<SalesInvoice> searchByNumber(@Param("tenantId") Long tenantId,
                                      @Param("companyId") Long companyId,
                                      @Param("term") String term,
                                      Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT i FROM SalesInvoice i WHERE i.tenantId = :tenantId AND i.companyId = :companyId "
            + "AND LOWER(i.invoiceNumber) LIKE LOWER(CONCAT('%', :term, '%')) "
            + "AND (i.branchId IS NULL OR i.branchId = :branchId)")
    org.springframework.data.domain.Page<SalesInvoice> searchByNumberAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("term") String term,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    /**
     * Sums the VAT register breakdown for issued invoices in a period, for the
     * sales register / VAT return. Returns {@code [taxable, exempt, zeroRated, vat, count]}.
     */
    @Query("SELECT COALESCE(SUM(i.taxableAmount), 0), COALESCE(SUM(i.exemptAmount), 0), "
            + "COALESCE(SUM(i.zeroRatedAmount), 0), COALESCE(SUM(i.vatAmount), 0), COUNT(i) "
            + "FROM SalesInvoice i WHERE i.tenantId = :tenantId AND i.companyId = :companyId "
            + "AND i.status IN :statuses AND (:fiscalYearId IS NULL OR i.fiscalYearId = :fiscalYearId) AND i.invoiceDate BETWEEN :from AND :to")
    Object[] sumRegister(@Param("tenantId") Long tenantId,
                         @Param("companyId") Long companyId,
                         @Param("statuses") List<SalesInvoiceStatus> statuses,
                         @Param("fiscalYearId") Long fiscalYearId,
                         @Param("from") java.time.LocalDate from,
                         @Param("to") java.time.LocalDate to);

    @org.springframework.data.jpa.repository.Query(
            "SELECT COALESCE(SUM(i.taxableAmount), 0), COALESCE(SUM(i.exemptAmount), 0), "
            + "COALESCE(SUM(i.zeroRatedAmount), 0), COALESCE(SUM(i.vatAmount), 0), COUNT(i) "
            + "FROM SalesInvoice i WHERE i.tenantId = :tenantId AND i.companyId = :companyId "
            + "AND i.status IN :statuses AND (:fiscalYearId IS NULL OR i.fiscalYearId = :fiscalYearId) AND i.invoiceDate BETWEEN :from AND :to "
            + "AND i.branchId = :branchId")
    Object[] sumRegisterByBranchOrNull(@Param("tenantId") Long tenantId,
                                     @Param("companyId") Long companyId,
                                     @Param("statuses") List<SalesInvoiceStatus> statuses,
                                     @Param("fiscalYearId") Long fiscalYearId,
                                     @Param("from") java.time.LocalDate from,
                                     @Param("to") java.time.LocalDate to,
                                     @Param("branchId") Long branchId);

    @org.springframework.data.jpa.repository.Query(
            "SELECT COALESCE(SUM(i.taxableAmount), 0), COALESCE(SUM(i.exemptAmount), 0), "
            + "COALESCE(SUM(i.zeroRatedAmount), 0), COALESCE(SUM(i.vatAmount), 0), COUNT(i) "
            + "FROM SalesInvoice i WHERE i.tenantId = :tenantId AND i.companyId = :companyId "
            + "AND i.status IN :statuses AND (:fiscalYearId IS NULL OR i.fiscalYearId = :fiscalYearId) AND i.invoiceDate BETWEEN :from AND :to "
            + "AND (i.branchId = :branchId OR i.branchId IS NULL)")
    Object[] sumRegisterByHeadOfficeBranch(@Param("tenantId") Long tenantId,
                                           @Param("companyId") Long companyId,
                                           @Param("statuses") List<SalesInvoiceStatus> statuses,
                                           @Param("fiscalYearId") Long fiscalYearId,
                                           @Param("from") java.time.LocalDate from,
                                           @Param("to") java.time.LocalDate to,
                                           @Param("branchId") Long branchId);

    List<SalesInvoice> findByTenantIdAndCompanyIdAndCbmsSyncedFalse(Long tenantId, Long companyId);

    List<SalesInvoice> findByCbmsSyncedFalseAndStatusIn(List<SalesInvoiceStatus> statuses);

    @Query("SELECT COALESCE(SUM(i.balanceAmount), 0) FROM SalesInvoice i "
            + "WHERE i.tenantId = :tenantId AND i.companyId = :companyId "
            + "AND i.customerId = :customerId AND i.status NOT IN ('CANCELLED', 'DRAFT') "
            + "AND i.balanceAmount > 0")
    java.math.BigDecimal sumOpenBalanceByCustomer(@Param("tenantId") Long tenantId,
                                                  @Param("companyId") Long companyId,
                                                  @Param("customerId") Long customerId);

    List<SalesInvoice> findByTenantIdAndCompanyIdAndCustomerIdAndBranchId(
            Long tenantId, Long companyId, Long customerId, Long branchId);

    @Query("SELECT i FROM SalesInvoice i WHERE i.tenantId = :tenantId AND i.companyId = :companyId "
            + "AND (:customerId IS NULL OR i.customerId = :customerId) "
            + "AND (:branchId IS NULL OR i.branchId = :branchId)")
    Page<SalesInvoice> findByFiltersStrict(@Param("tenantId") Long tenantId,
                                           @Param("companyId") Long companyId,
                                           @Param("customerId") Long customerId,
                                           @Param("branchId") Long branchId,
                                           Pageable pageable);

    @Query("SELECT i FROM SalesInvoice i WHERE i.tenantId = :tenantId AND i.companyId = :companyId "
            + "AND (:customerId IS NULL OR i.customerId = :customerId) "
            + "AND (:branchId IS NULL OR i.branchId = :branchId OR i.branchId IS NULL OR i.branchId = 0)")
    Page<SalesInvoice> findByFiltersHeadOffice(@Param("tenantId") Long tenantId,
                                               @Param("companyId") Long companyId,
                                               @Param("customerId") Long customerId,
                                               @Param("branchId") Long branchId,
                                               Pageable pageable);

    @Query("SELECT MAX(i.invoiceDate) FROM SalesInvoice i "
            + "WHERE i.companyId = :companyId "
            + "AND ((:branchId IS NULL AND i.branchId IS NULL) OR i.branchId = :branchId) "
            + "AND ((:fiscalYearId IS NULL AND i.fiscalYearId IS NULL) OR i.fiscalYearId = :fiscalYearId) "
            + "AND i.status IN ("
            + "  com.erp.business.sales.invoice.domain.SalesInvoiceStatus.ISSUED, "
            + "  com.erp.business.sales.invoice.domain.SalesInvoiceStatus.PARTIALLY_PAID, "
            + "  com.erp.business.sales.invoice.domain.SalesInvoiceStatus.PAID"
            + ") "
            + "AND i.invoiceNumber IS NOT NULL")
    Optional<java.time.LocalDate> findMaxIssuedInvoiceDate(
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("fiscalYearId") Long fiscalYearId);
}
