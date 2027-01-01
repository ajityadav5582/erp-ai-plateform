package com.erp.business.procurement.purchaseinvoice.infrastructure.persistence;

import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface PurchaseInvoiceLineRepository extends JpaRepository<PurchaseInvoiceLine, Long> {

    /**
     * Returns per-invoice, per-effective-tax-category aggregated amounts for a set of invoices.
     * Only TAXABLE lines with tax_amount > 0 count as TAXABLE; 0-tax TAXABLE lines collapse to NON_TAXABLE.
     * Columns: invoice_id, effective_category, sum(line_amount), sum(taxable_amount), sum(tax_amount)
     */
    @Query(value = "SELECT pil.purchase_invoice_id, "
            + "CASE WHEN pil.tax_category = 'TAXABLE' AND COALESCE(pil.tax_amount, 0) > 0 "
            + "     THEN 'TAXABLE' "
            + "     WHEN pil.tax_category = 'TAXABLE' "
            + "     THEN 'NON_TAXABLE' "
            + "     ELSE COALESCE(pil.tax_category, 'NON_TAXABLE') END AS effective_category, "
            + "COALESCE(SUM(pil.line_amount), 0), "
            + "COALESCE(SUM(pil.taxable_amount), 0), "
            + "COALESCE(SUM(pil.tax_amount), 0) "
            + "FROM purchase_invoice_lines pil "
            + "WHERE pil.purchase_invoice_id IN :invoiceIds "
            + "GROUP BY pil.purchase_invoice_id, effective_category",
            nativeQuery = true)
    List<Object[]> aggregateByInvoiceAndTaxCategory(@Param("invoiceIds") List<Long> invoiceIds);
}
