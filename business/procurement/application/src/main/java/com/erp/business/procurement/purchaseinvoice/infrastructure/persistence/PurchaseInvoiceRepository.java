package com.erp.business.procurement.purchaseinvoice.infrastructure.persistence;

import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoice;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Read access to supplier invoices.
 *
 * <p>Every finder is scoped by tenant and company. All companies in a tenant share one
 * tenant id, so a tenant-only lookup would return another company's payable.
 */
public interface PurchaseInvoiceRepository extends JpaRepository<PurchaseInvoice, Long> {

    Optional<PurchaseInvoice> findByTenantIdAndCompanyIdAndId(
            Long tenantId, Long companyId, Long id);

    @Query("SELECT i FROM PurchaseInvoice i LEFT JOIN FETCH i.lines "
         + "WHERE i.tenantId = :tenantId AND i.companyId = :companyId AND i.id = :id")
    Optional<PurchaseInvoice> findWithLinesByTenantIdAndCompanyIdAndId(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("id") Long id);

    /**
     * Loads an invoice under a pessimistic write lock.
     *
     * <p>Required when applying a payment: two payments arriving at once would otherwise
     * both read the same balance and both be accepted, over-settling the invoice.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM PurchaseInvoice i WHERE i.tenantId = :tenantId "
         + "AND i.companyId = :companyId AND i.id = :id")
    Optional<PurchaseInvoice> findByIdForUpdate(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("id") Long id);

    /**
     * Loads multiple invoices under pessimistic write locks.
     *
     * <p>Callers must pass IDs sorted in canonical (ascending) order to guarantee
     * deterministic lock acquisition and eliminate database deadlocks.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM PurchaseInvoice i WHERE i.tenantId = :tenantId "
         + "AND i.companyId = :companyId AND i.id IN :ids")
    java.util.List<PurchaseInvoice> findAllByIdForUpdate(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("ids") java.util.List<Long> ids);

    boolean existsByTenantIdAndCompanyIdAndId(Long tenantId, Long companyId, Long id);

    /**
     * The invoice raised against a delivery, if any. Guards against billing twice.
     */
    Optional<PurchaseInvoice> findByTenantIdAndCompanyIdAndGoodsReceiptId(
            Long tenantId, Long companyId, Long goodsReceiptId);

    @Query("SELECT i FROM PurchaseInvoice i WHERE i.tenantId = :tenantId "
         + "AND i.companyId = :companyId")
    Page<PurchaseInvoice> findInScope(Long tenantId, Long companyId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT i FROM PurchaseInvoice i WHERE i.tenantId = :tenantId AND i.companyId = :companyId "
            + "AND (i.branchId IS NULL OR i.branchId = :branchId)")
    org.springframework.data.domain.Page<PurchaseInvoice> findInScopeByBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    /**
     * Invoices still owing money, oldest due date first. This is the accounts payable
     * ageing worklist.
     */
    @Query("SELECT i FROM PurchaseInvoice i WHERE i.tenantId = :tenantId "
         + "AND i.companyId = :companyId AND i.status IN "
         + "(com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceStatus.APPROVED, "
         + " com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceStatus.PARTIALLY_PAID)")
    Page<PurchaseInvoice> findOutstanding(Long tenantId, Long companyId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT i FROM PurchaseInvoice i WHERE i.tenantId = :tenantId "
            + "AND i.companyId = :companyId AND i.status IN "
            + "(com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceStatus.APPROVED, "
            + " com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceStatus.PARTIALLY_PAID) "
            + "AND (i.branchId IS NULL OR i.branchId = :branchId)")
    org.springframework.data.domain.Page<PurchaseInvoice> findOutstandingByBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    /**
     * Invoices still owing money for a specific supplier, oldest due date first.
     */
    @Query("SELECT i FROM PurchaseInvoice i WHERE i.tenantId = :tenantId "
         + "AND i.companyId = :companyId AND i.supplierId = :supplierId AND i.status IN "
         + "(com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceStatus.APPROVED, "
         + " com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceStatus.PARTIALLY_PAID)")
    Page<PurchaseInvoice> findOutstandingBySupplier(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("supplierId") Long supplierId,
            Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            "SELECT i FROM PurchaseInvoice i WHERE i.tenantId = :tenantId "
            + "AND i.companyId = :companyId AND i.supplierId = :supplierId "
            + "AND i.status IN (com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceStatus.APPROVED, "
            + "com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceStatus.PARTIALLY_PAID) "
            + "AND (i.branchId IS NULL OR i.branchId = :branchId)")
    org.springframework.data.domain.Page<PurchaseInvoice> findOutstandingBySupplierAndBranchOrNull(
            @org.springframework.data.repository.query.Param("tenantId") Long tenantId,
            @org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("supplierId") Long supplierId,
            @org.springframework.data.repository.query.Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);

    java.util.List<PurchaseInvoice> findByTenantIdAndCompanyIdAndSupplierId(
            Long tenantId, Long companyId, Long supplierId);

    /**
     * Whether this supplier already has an invoice carrying that number.
     *
     * <p>The number belongs to the supplier, so it is unique per supplier rather than per
     * company: two suppliers both numbering from one is normal and must not collide.
     */
    boolean existsByTenantIdAndCompanyIdAndSupplierIdAndInvoiceNumber(
            Long tenantId, Long companyId, Long supplierId, String invoiceNumber);

    @Query(value = "SELECT pi.id, pi.invoice_date, pi.invoice_number, pi.supplier_name, "
            + "COALESCE(NULLIF(BTRIM(pi.supplier_tax_id), ''), NULLIF(BTRIM(pi.supplier_vat_registration_number), ''), NULLIF(BTRIM(s.tax_id), ''), NULLIF(BTRIM(s.vat_registration_number), '')) AS supplier_pan, "
            + "pi.total_amount, pi.subtotal_amount, pi.tax_amount, "
            + "pi.is_import, pi.customs_declaration_no, "
            + "COALESCE(NULLIF(BTRIM(pi.supplier_vat_registration_status), ''), NULLIF(BTRIM(s.vat_registration_status), '')) AS supplier_vat_status, "
            + "(SELECT SUM(COALESCE(pil.customs_value, pil.line_amount) + COALESCE(pil.customs_duty, 0) + COALESCE(pil.excise_amount, 0)) "
            + " FROM purchase_invoice_lines pil WHERE pil.purchase_invoice_id = pi.id "
            + " AND pil.tax_category = 'TAXABLE' AND COALESCE(pil.tax_amount, 0) > 0) AS import_taxable_base "
            + "FROM purchase_invoices pi LEFT JOIN suppliers s "
            + "ON s.id = pi.supplier_id AND s.tenant_id = pi.tenant_id "
            + "WHERE pi.tenant_id = :tenantId AND pi.company_id = :companyId "
            + "AND pi.status NOT IN ('CANCELLED', 'DRAFT') "
            + "AND (CAST(:fiscalYearId AS BIGINT) IS NULL OR pi.fiscal_year_id = CAST(:fiscalYearId AS BIGINT)) "
            + "AND (CAST(:supplierId AS BIGINT) IS NULL OR pi.supplier_id = CAST(:supplierId AS BIGINT)) "
            + "AND (CAST(:fromDate AS DATE) IS NULL OR pi.invoice_date >= CAST(:fromDate AS DATE)) "
            + "AND (CAST(:toDate AS DATE) IS NULL OR pi.invoice_date <= CAST(:toDate AS DATE)) "
            + "ORDER BY pi.invoice_date DESC, pi.id DESC",
            countQuery = "SELECT COUNT(*) FROM purchase_invoices pi "
                    + "WHERE pi.tenant_id = :tenantId AND pi.company_id = :companyId "
                    + "AND pi.status NOT IN ('CANCELLED', 'DRAFT') "
                    + "AND (CAST(:fiscalYearId AS BIGINT) IS NULL OR pi.fiscal_year_id = CAST(:fiscalYearId AS BIGINT)) "
                    + "AND (CAST(:supplierId AS BIGINT) IS NULL OR pi.supplier_id = CAST(:supplierId AS BIGINT)) "
                    + "AND (CAST(:fromDate AS DATE) IS NULL OR pi.invoice_date >= CAST(:fromDate AS DATE)) "
                    + "AND (CAST(:toDate AS DATE) IS NULL OR pi.invoice_date <= CAST(:toDate AS DATE))",
            nativeQuery = true)
    org.springframework.data.domain.Page<Object[]> findPurchaseBook(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("fiscalYearId") Long fiscalYearId,
            @Param("supplierId") Long supplierId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            org.springframework.data.domain.Pageable pageable);

    @Query(value = "SELECT pi.id, pi.invoice_date, pi.invoice_number, pi.supplier_name, "
            + "COALESCE(NULLIF(BTRIM(pi.supplier_tax_id), ''), NULLIF(BTRIM(pi.supplier_vat_registration_number), ''), NULLIF(BTRIM(s.tax_id), ''), NULLIF(BTRIM(s.vat_registration_number), '')) AS supplier_pan, "
            + "pi.total_amount, pi.subtotal_amount, pi.tax_amount, "
            + "pi.is_import, pi.customs_declaration_no, "
            + "COALESCE(NULLIF(BTRIM(pi.supplier_vat_registration_status), ''), NULLIF(BTRIM(s.vat_registration_status), '')) AS supplier_vat_status, "
            + "(SELECT SUM(COALESCE(pil.customs_value, pil.line_amount) + COALESCE(pil.customs_duty, 0) + COALESCE(pil.excise_amount, 0)) "
            + " FROM purchase_invoice_lines pil WHERE pil.purchase_invoice_id = pi.id "
            + " AND pil.tax_category = 'TAXABLE' AND COALESCE(pil.tax_amount, 0) > 0) AS import_taxable_base "
            + "FROM purchase_invoices pi LEFT JOIN suppliers s "
            + "ON s.id = pi.supplier_id AND s.tenant_id = pi.tenant_id "
            + "WHERE pi.tenant_id = :tenantId AND pi.company_id = :companyId "
            + "AND pi.status NOT IN ('CANCELLED', 'DRAFT') "
            + "AND (CAST(:fiscalYearId AS BIGINT) IS NULL OR pi.fiscal_year_id = CAST(:fiscalYearId AS BIGINT)) "
            + "AND (CAST(:supplierId AS BIGINT) IS NULL OR pi.supplier_id = CAST(:supplierId AS BIGINT)) "
            + "AND (CAST(:fromDate AS DATE) IS NULL OR pi.invoice_date >= CAST(:fromDate AS DATE)) "
            + "AND (CAST(:toDate AS DATE) IS NULL OR pi.invoice_date <= CAST(:toDate AS DATE)) "
            + "AND (CAST(:branchId AS BIGINT) IS NULL OR pi.branch_id = CAST(:branchId AS BIGINT)) "
            + "ORDER BY pi.invoice_date DESC, pi.id DESC",
            countQuery = "SELECT COUNT(*) FROM purchase_invoices pi "
                    + "WHERE pi.tenant_id = :tenantId AND pi.company_id = :companyId "
                    + "AND pi.status NOT IN ('CANCELLED', 'DRAFT') "
                    + "AND (CAST(:fiscalYearId AS BIGINT) IS NULL OR pi.fiscal_year_id = CAST(:fiscalYearId AS BIGINT)) "
                    + "AND (CAST(:supplierId AS BIGINT) IS NULL OR pi.supplier_id = CAST(:supplierId AS BIGINT)) "
                    + "AND (CAST(:fromDate AS DATE) IS NULL OR pi.invoice_date >= CAST(:fromDate AS DATE)) "
                    + "AND (CAST(:toDate AS DATE) IS NULL OR pi.invoice_date <= CAST(:toDate AS DATE)) "
                    + "AND (CAST(:branchId AS BIGINT) IS NULL OR pi.branch_id = CAST(:branchId AS BIGINT))",
            nativeQuery = true)
    org.springframework.data.domain.Page<Object[]> findPurchaseBookByBranch(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("fiscalYearId") Long fiscalYearId,
            @Param("supplierId") Long supplierId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("branchId") Long branchId,
            org.springframework.data.domain.Pageable pageable);
}
