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

    Page<PosTransaction> findByTenantIdAndCompanyIdAndStatus(Long tenantId, Long companyId,
                                                             PosTransactionStatus status, Pageable pageable);

    Page<PosTransaction> findByTenantIdAndCompanyIdAndSessionId(Long tenantId, Long companyId,
                                                                Long sessionId, Pageable pageable);

    Page<PosTransaction> findByTenantIdAndCompanyIdAndRegisterId(Long tenantId, Long companyId,
                                                                 Long registerId, Pageable pageable);

    Page<PosTransaction> findByTenantIdAndCompanyIdAndCustomerId(Long tenantId, Long companyId,
                                                                 Long customerId, Pageable pageable);

    @Query("SELECT t FROM PosTransaction t WHERE t.tenantId = :tenantId AND t.companyId = :companyId "
            + "AND LOWER(t.transactionNumber) LIKE LOWER(CONCAT('%', :term, '%'))")
    Page<PosTransaction> search(@Param("tenantId") Long tenantId,
                                @Param("companyId") Long companyId,
                                @Param("term") String term,
                                Pageable pageable);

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

    @Query(value = "SELECT COALESCE(SUM(total_amount),0), COALESCE(SUM(taxable_amount),0), COALESCE(SUM(vat_amount),0), " +
            "COALESCE(SUM(CASE WHEN payment_method='CASH' THEN total_amount ELSE 0 END),0), " +
            "COALESCE(SUM(CASE WHEN payment_method='QR' THEN total_amount ELSE 0 END),0), " +
            "COALESCE(SUM(CASE WHEN payment_method='CARD' THEN total_amount ELSE 0 END),0), " +
            "MIN(transaction_number), MAX(transaction_number), COUNT(*) " +
            "FROM pos_transactions WHERE session_id = :sessionId", nativeQuery = true)
    Object[] aggregateBySession(@Param("sessionId") Long sessionId);

    @Query(value = "SELECT pt.transaction_number, pt.transaction_date, pt.customer_name, pt.customer_pan_number, " +
            "pt.total_amount, pt.exempt_amount, 0, pt.taxable_amount, pt.vat_amount, pt.status " +
            "FROM pos_transactions pt WHERE pt.company_id = :companyId AND pt.status IN ('COMPLETED','CREDIT_NOTE') " +
            "  AND NOT EXISTS (SELECT 1 FROM sales_invoices si WHERE si.pos_transaction_id = pt.id) " +
            "UNION ALL " +
            "SELECT si.invoice_number AS transaction_number, si.invoice_date AS transaction_date, si.customer_name, si.customer_pan_number, " +
            "si.total_amount, si.exempt_amount, 0, si.taxable_amount, si.vat_amount, si.status " +
            "FROM sales_invoices si WHERE si.company_id = :companyId AND si.status NOT IN ('CANCELLED','DRAFT') " +
            "ORDER BY transaction_date DESC", nativeQuery = true)
    List<Object[]> findSalesBook(@Param("companyId") Long companyId);

    @Query(value = "SELECT transaction_number, transaction_date, customer_name, customer_pan_number, " +
            "total_amount, taxable_amount, vat_amount, void_reason, cbms_synced " +
            "FROM pos_transactions WHERE company_id = :companyId AND status = 'CREDIT_NOTE' " +
            "ORDER BY transaction_date", nativeQuery = true)
    List<Object[]> findCreditNotes(@Param("companyId") Long companyId);
}
