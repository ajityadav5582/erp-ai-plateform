package com.erp.business.pos.transaction.infrastructure.persistence;

import com.erp.business.pos.domain.PosTransaction;
import com.erp.business.pos.domain.PosTransactionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Persistence port for the {@link PosTransaction} aggregate. Every finder is
 * tenant- and company-scoped so a query can never leak across a company boundary.
 */
public interface PosTransactionRepository extends JpaRepository<PosTransaction, Long> {

    Optional<PosTransaction> findByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    Optional<PosTransaction> findByTenantIdAndCompanyIdAndTransactionNumber(Long tenantId, Long companyId,
                                                                            String transactionNumber);

    boolean existsByTenantIdAndCompanyIdAndTransactionNumber(Long tenantId, Long companyId,
                                                             String transactionNumber);

    Page<PosTransaction> findByTenantIdAndCompanyId(Long tenantId, Long companyId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT t FROM PosTransaction t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND (t.branchId IS NULL OR t.branchId = :branchId)")
    org.springframework.data.domain.Page<PosTransaction> findByTenantIdAndCompanyIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<PosTransaction> findByTenantIdAndCompanyIdAndStatus(Long tenantId, Long companyId,
                                                             PosTransactionStatus status, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT t FROM PosTransaction t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND t.status = :status AND (t.branchId IS NULL OR t.branchId = :branchId)")
    org.springframework.data.domain.Page<PosTransaction> findByTenantIdAndCompanyIdAndStatusAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("status") PosTransactionStatus status,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<PosTransaction> findByTenantIdAndCompanyIdAndSessionId(Long tenantId, Long companyId,
                                                                Long sessionId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT t FROM PosTransaction t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND t.sessionId = :sessionId AND (t.branchId IS NULL OR t.branchId = :branchId)")
    org.springframework.data.domain.Page<PosTransaction> findByTenantIdAndCompanyIdAndSessionIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("sessionId") Long sessionId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<PosTransaction> findByTenantIdAndCompanyIdAndRegisterId(Long tenantId, Long companyId,
                                                                 Long registerId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT t FROM PosTransaction t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND t.registerId = :registerId AND (t.branchId IS NULL OR t.branchId = :branchId)")
    org.springframework.data.domain.Page<PosTransaction> findByTenantIdAndCompanyIdAndRegisterIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("registerId") Long registerId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    Page<PosTransaction> findByTenantIdAndCompanyIdAndCustomerId(Long tenantId, Long companyId,
                                                                 Long customerId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT t FROM PosTransaction t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND t.customerId = :customerId AND (t.branchId IS NULL OR t.branchId = :branchId)")
    org.springframework.data.domain.Page<PosTransaction> findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("customerId") Long customerId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    @Query("SELECT t FROM PosTransaction t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND LOWER(t.transactionNumber) LIKE LOWER(CONCAT('%', :term, '%'))")
    Page<PosTransaction> search(@Param("tenantId") Long tenantId,
                                @Param("companyId") Long companyId,
                                @Param("term") String term,
                                Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT t FROM PosTransaction t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND LOWER(t.transactionNumber) LIKE LOWER(CONCAT('%', :term, '%')) "
            + "AND (t.branchId IS NULL OR t.branchId = :branchId)")
    org.springframework.data.domain.Page<PosTransaction> searchByBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("term") String term,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    @Query("SELECT t FROM PosTransaction t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND (:status IS NULL OR t.status = :status) "
            + "AND (:registerId IS NULL OR t.registerId = :registerId) "
            + "AND (:sessionId IS NULL OR t.sessionId = :sessionId)")
    Page<PosTransaction> filterTransactionsNoTerm(@Param("tenantId") Long tenantId,
                                                 @Param("companyId") Long companyId,
                                                 @Param("status") PosTransactionStatus status,
                                                 @Param("registerId") Long registerId,
                                                 @Param("sessionId") Long sessionId,
                                                 Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT t FROM PosTransaction t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND (:status IS NULL OR t.status = :status) "
            + "AND (:registerId IS NULL OR t.registerId = :registerId) "
            + "AND (:sessionId IS NULL OR t.sessionId = :sessionId) "
            + "AND (t.branchId IS NULL OR t.branchId = :branchId)")
    org.springframework.data.domain.Page<PosTransaction> filterTransactionsNoTermAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("status") PosTransactionStatus status,
            @org.springframework.data.repository.query.Param("registerId") Long registerId,
            @org.springframework.data.repository.query.Param("sessionId") Long sessionId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    @Query("SELECT t FROM PosTransaction t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND (:status IS NULL OR t.status = :status) "
            + "AND (:registerId IS NULL OR t.registerId = :registerId) "
            + "AND (:sessionId IS NULL OR t.sessionId = :sessionId) "
            + "AND (LOWER(t.transactionNumber) LIKE :pattern "
            + "     OR LOWER(t.customerName) LIKE :pattern "
            + "     OR (t.customerPanNumber IS NOT NULL AND LOWER(t.customerPanNumber) LIKE :pattern))")
    Page<PosTransaction> filterTransactionsWithPattern(@Param("tenantId") Long tenantId,
                                                       @Param("companyId") Long companyId,
                                                       @Param("status") PosTransactionStatus status,
                                                       @Param("registerId") Long registerId,
                                                       @Param("sessionId") Long sessionId,
                                                       @Param("pattern") String pattern,
                                                       Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT t FROM PosTransaction t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND (:status IS NULL OR t.status = :status) "
            + "AND (:registerId IS NULL OR t.registerId = :registerId) "
            + "AND (:sessionId IS NULL OR t.sessionId = :sessionId) "
            + "AND (LOWER(t.transactionNumber) LIKE :pattern "
            + "     OR LOWER(t.customerName) LIKE :pattern "
            + "     OR (t.customerPanNumber IS NOT NULL AND LOWER(t.customerPanNumber) LIKE :pattern)) "
            + "AND (t.branchId IS NULL OR t.branchId = :branchId)")
    org.springframework.data.domain.Page<PosTransaction> filterTransactionsWithPatternAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("status") PosTransactionStatus status,
            @org.springframework.data.repository.query.Param("registerId") Long registerId,
            @org.springframework.data.repository.query.Param("sessionId") Long sessionId,
            @org.springframework.data.repository.query.Param("pattern") String pattern,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    @Query("SELECT t FROM PosTransaction t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND (:customerId IS NULL OR t.customerId = :customerId) "
            + "AND (:status IS NULL OR t.status = :status) "
            + "AND (:registerId IS NULL OR t.registerId = :registerId) "
            + "AND (:sessionId IS NULL OR t.sessionId = :sessionId) "
            + "AND (:branchId IS NULL OR t.branchId = :branchId)")
    Page<PosTransaction> filterTransactionsNoTermStrict(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("customerId") Long customerId,
            @Param("status") PosTransactionStatus status,
            @Param("registerId") Long registerId,
            @Param("sessionId") Long sessionId,
            @Param("branchId") Long branchId,
            Pageable pageable);

    @Query("SELECT t FROM PosTransaction t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND (:customerId IS NULL OR t.customerId = :customerId) "
            + "AND (:status IS NULL OR t.status = :status) "
            + "AND (:registerId IS NULL OR t.registerId = :registerId) "
            + "AND (:sessionId IS NULL OR t.sessionId = :sessionId) "
            + "AND (LOWER(t.transactionNumber) LIKE :pattern "
            + "     OR LOWER(t.customerName) LIKE :pattern "
            + "     OR (t.customerPanNumber IS NOT NULL AND LOWER(t.customerPanNumber) LIKE :pattern)) "
            + "AND (:branchId IS NULL OR t.branchId = :branchId)")
    Page<PosTransaction> filterTransactionsWithPatternStrict(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("customerId") Long customerId,
            @Param("status") PosTransactionStatus status,
            @Param("registerId") Long registerId,
            @Param("sessionId") Long sessionId,
            @Param("pattern") String pattern,
            @Param("branchId") Long branchId,
            Pageable pageable);

    // -----------------------------------------------------------------------
    // CBMS outbox (used by PosCbmsSyncWorker)
    // -----------------------------------------------------------------------

    /**
     * Completed sales not yet pushed to IRD CBMS — the outbox query.
     *
     * <p>Deliberately unscoped: the scheduler has no tenant context, and the
     * outbox must drain every company's pending bills, exactly as the Sales
     * module's worker does.
     */
    List<PosTransaction> findByCbmsSyncedFalseAndStatus(PosTransactionStatus status);

    /** Every transaction still awaiting a CBMS push, for the status endpoint. */
    List<PosTransaction> findByTenantIdAndCompanyIdAndCbmsSyncedFalse(Long tenantId, Long companyId);

    @Query("SELECT t FROM PosTransaction t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND t.customerId = :customerId "
            + "AND t.status = com.erp.business.pos.domain.PosTransactionStatus.COMPLETED "
            + "AND (:branchId IS NULL OR t.branchId = :branchId)")
    List<PosTransaction> findCompletedByCustomer(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("customerId") Long customerId,
            @Param("branchId") Long branchId);

    @Query("SELECT COUNT(t) FROM PosTransaction t "
            + "WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND t.cbmsSynced = false "
            + "AND t.status IN (com.erp.business.pos.domain.PosTransactionStatus.COMPLETED, "
            + "                 com.erp.business.pos.domain.PosTransactionStatus.CREDIT_NOTE)")
    long countPendingCbms(@Param("tenantId") Long tenantId, @Param("companyId") Long companyId);

    @Query("SELECT COUNT(t) FROM PosTransaction t "
            + "WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND t.cbmsSynced = false "
            + "AND t.status IN (com.erp.business.pos.domain.PosTransactionStatus.COMPLETED, "
            + "                 com.erp.business.pos.domain.PosTransactionStatus.CREDIT_NOTE) "
            + "AND (t.branchId IS NULL OR t.branchId = :branchId)")
    long countPendingCbmsByBranchOrNull(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId);

    @Query(value = "SELECT COALESCE(SUM(total_amount),0), COALESCE(SUM(taxable_amount),0), COALESCE(SUM(vat_amount),0), " +
            "COALESCE(SUM(CASE WHEN payment_method='CASH' THEN total_amount ELSE 0 END),0), " +
            "COALESCE(SUM(CASE WHEN payment_method='QR' THEN total_amount ELSE 0 END),0), " +
            "COALESCE(SUM(CASE WHEN payment_method='CARD' THEN total_amount ELSE 0 END),0), " +
            "MIN(transaction_number), MAX(transaction_number), COUNT(*) " +
            "FROM pos_transactions WHERE session_id = :sessionId", nativeQuery = true)
    Object[] aggregateBySession(@Param("sessionId") Long sessionId);

    @Query(value = "SELECT pt.transaction_number, pt.transaction_date, pt.customer_name, pt.customer_pan_number, " +
            "pt.total_amount, pt.exempt_amount, pt.zero_rated_amount, pt.taxable_amount, pt.vat_amount, CAST(pt.status AS VARCHAR(32)) AS status " +
            "FROM pos_transactions pt WHERE (:tenantId IS NULL OR pt.tenant_id = :tenantId) " +
            "  AND pt.company_id = :companyId AND pt.status IN ('COMPLETED','CREDIT_NOTE') " +
            "  AND (:fiscalYearId IS NULL OR pt.fiscal_year_id = :fiscalYearId) " +
            "  AND (:branchId IS NULL OR pt.branch_id = :branchId " +
            "       OR (pt.branch_id IS NULL AND EXISTS (" +
            "           SELECT 1 FROM branches b WHERE b.id = :branchId AND b.company_id = pt.company_id " +
            "           AND (b.is_head_office = TRUE OR UPPER(b.branch_code) = 'HO')))) " +
            "  AND NOT EXISTS (SELECT 1 FROM sales_invoices si WHERE si.pos_transaction_id = pt.id) " +
            "UNION ALL " +
            "SELECT si.invoice_number AS transaction_number, si.invoice_date AS transaction_date, si.customer_name, si.customer_pan_number, " +
            "si.total_amount, si.exempt_amount, si.zero_rated_amount, si.taxable_amount, si.vat_amount, CAST(si.status AS VARCHAR(32)) AS status " +
            "FROM sales_invoices si WHERE (:tenantId IS NULL OR si.tenant_id = :tenantId) " +
            "  AND si.company_id = :companyId AND si.status IN ('ISSUED','PARTIALLY_PAID','PAID') " +
            "  AND (:fiscalYearId IS NULL OR si.fiscal_year_id = :fiscalYearId) " +
            "  AND (:branchId IS NULL OR si.branch_id = :branchId " +
            "       OR (si.branch_id IS NULL AND EXISTS (" +
            "           SELECT 1 FROM branches b WHERE b.id = :branchId AND b.company_id = si.company_id " +
            "           AND (b.is_head_office = TRUE OR UPPER(b.branch_code) = 'HO')))) " +
            "ORDER BY transaction_date DESC", nativeQuery = true)
    List<Object[]> findSalesBook(@Param("tenantId") Long tenantId,
                                 @Param("companyId") Long companyId,
                                 @Param("fiscalYearId") Long fiscalYearId,
                                 @Param("branchId") Long branchId);

    @Query(value = "SELECT COALESCE(SUM(pt.taxable_amount), 0), COALESCE(SUM(pt.exempt_amount), 0), " +
            "COALESCE(SUM(pt.zero_rated_amount), 0), COALESCE(SUM(pt.vat_amount), 0), COUNT(*) " +
            "FROM pos_transactions pt " +
            "WHERE pt.tenant_id = :tenantId AND pt.company_id = :companyId " +
            "  AND pt.status = 'COMPLETED' " +
            "  AND (:fiscalYearId IS NULL OR pt.fiscal_year_id = :fiscalYearId) " +
            "  AND pt.transaction_date BETWEEN :from AND :to " +
            "  AND (:branchId IS NULL OR pt.branch_id = :branchId " +
            "       OR (:includeNullBranch = TRUE AND pt.branch_id IS NULL)) " +
            "  AND NOT EXISTS (SELECT 1 FROM sales_invoices si WHERE si.pos_transaction_id = pt.id)",
            nativeQuery = true)
    Object[] sumUninvoicedCompletedRegister(@Param("tenantId") Long tenantId,
                                            @Param("companyId") Long companyId,
                                            @Param("fiscalYearId") Long fiscalYearId,
                                            @Param("from") java.time.LocalDate from,
                                            @Param("to") java.time.LocalDate to,
                                            @Param("branchId") Long branchId,
                                            @Param("includeNullBranch") boolean includeNullBranch);

    @Query(value = "SELECT pt.transaction_number, pt.transaction_date, pt.customer_name, pt.customer_pan_number, " +
            "pt.total_amount, pt.exempt_amount, 0, pt.taxable_amount, pt.vat_amount, CAST(pt.status AS VARCHAR(32)) AS status " +
            "FROM pos_transactions pt WHERE pt.company_id = :companyId AND pt.status IN ('COMPLETED','CREDIT_NOTE','VOIDED') " +
            "  AND (:branchId IS NULL OR pt.branch_id = :branchId) " +
            "  AND NOT EXISTS (SELECT 1 FROM sales_invoices si WHERE si.pos_transaction_id = pt.id) " +
            "UNION ALL " +
            "SELECT si.invoice_number AS transaction_number, si.invoice_date AS transaction_date, si.customer_name, si.customer_pan_number, " +
            "si.total_amount, si.exempt_amount, 0, si.taxable_amount, si.vat_amount, " +
            "CASE WHEN CAST(si.status AS VARCHAR(32)) = 'CANCELLED' THEN 'VOIDED' ELSE CAST(si.status AS VARCHAR(32)) END AS status " +
            "FROM sales_invoices si WHERE si.company_id = :companyId AND si.status != 'DRAFT' " +
            "  AND (:branchId IS NULL OR si.branch_id = :branchId) " +
            "ORDER BY transaction_date DESC", nativeQuery = true)
    List<Object[]> findAuditorSalesBook(@Param("companyId") Long companyId, @Param("branchId") Long branchId);

    @Query(value = "SELECT transaction_number, transaction_date, customer_name, customer_pan_number, " +
            "total_amount, taxable_amount, vat_amount, void_reason, cbms_synced " +
            "FROM pos_transactions WHERE company_id = :companyId AND status = 'CREDIT_NOTE' " +
            "  AND (:branchId IS NULL OR branch_id = :branchId) " +
            "ORDER BY transaction_date", nativeQuery = true)
    List<Object[]> findCreditNotes(@Param("companyId") Long companyId, @Param("branchId") Long branchId);

    @Query(value = "SELECT o.invoice_number, o.last_response_code, o.last_error_message, " +
            "o.created_at, o.last_attempted_at, o.sync_status " +
            "FROM ird_sync_outbox o " +
            "WHERE o.company_id = :companyId " +
            "  AND o.sync_status IN ('SYNCED', 'FAILED', 'DEAD_LETTER') " +
            "  AND (:branchId IS NULL " +
            "       OR (o.source_module = 'POS' AND EXISTS (" +
            "           SELECT 1 FROM pos_transactions pt " +
            "           WHERE pt.id = o.source_transaction_id AND pt.company_id = o.company_id AND pt.branch_id = :branchId)) " +
            "       OR (o.source_module = 'SALES' AND o.invoice_type = 'SALES_BILL' AND EXISTS (" +
            "           SELECT 1 FROM sales_invoices si " +
            "           WHERE si.id = o.source_transaction_id AND si.company_id = o.company_id AND si.branch_id = :branchId)) " +
            "       OR (o.source_module = 'SALES' AND o.invoice_type = 'CREDIT_NOTE' AND EXISTS (" +
            "           SELECT 1 FROM sales_returns sr " +
            "           WHERE sr.id = o.source_transaction_id AND sr.company_id = o.company_id AND sr.branch_id = :branchId))) " +
            "ORDER BY o.created_at DESC", nativeQuery = true)
    List<Object[]> findAuditorCbmsLogs(@Param("companyId") Long companyId, @Param("branchId") Long branchId);
}
