package com.erp.business.sales.register;

import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.register.dto.SalesRegisterResponse;
import com.erp.business.sales.salesreturn.domain.ReturnStatus;
import com.erp.business.sales.salesreturn.infrastructure.persistence.SalesReturnRepository;
import com.erp.business.sales.shared.security.SalesInvoicePermissions;
import com.erp.platform.security.annotation.RequiresPermission;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Sales register implementation.
 *
 * <p>Sums the issued invoices and the posted credit notes in the period with two
 * aggregate queries, then nets the credits off the sales. Only settled-or-issued
 * invoices count as sales; drafts and cancelled invoices are excluded, as are
 * draft and cancelled credit notes.
 */
@Service
public class SalesRegisterServiceImpl implements SalesRegisterService {

    private final SalesInvoiceRepository invoiceRepository;
    private final SalesReturnRepository returnRepository;

    private BranchScopeGuard branchScopeGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    public SalesRegisterServiceImpl(SalesInvoiceRepository invoiceRepository,
                                    SalesReturnRepository returnRepository) {
        this.invoiceRepository = invoiceRepository;
        this.returnRepository = returnRepository;
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public SalesRegisterResponse getRegister(Long tenantId, Long companyId, LocalDate from, LocalDate to) {
        return getRegister(tenantId, companyId, null, from, to);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public SalesRegisterResponse getRegister(Long tenantId, Long companyId, Long fiscalYearId, LocalDate from, LocalDate to) {
        return getRegister(tenantId, companyId, fiscalYearId, from, to, null, false);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(SalesInvoicePermissions.SALES_INVOICE_VIEW)
    public SalesRegisterResponse getRegister(Long tenantId, Long companyId, Long fiscalYearId,
                                             LocalDate from, LocalDate to,
                                             Long branchId, boolean includeAllBranches) {
        Long selectedBranch;
        if (branchScopeGuard != null) {
            selectedBranch = branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(branchId, includeAllBranches);
        } else if (includeAllBranches) {
            if (!(BranchReadScope.resolveReadPolicy() instanceof BranchReadScope.BranchReadPolicy.CompanyWide)) {
                throw new com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException(
                        "Company-wide consolidated view requires Head Office / company-wide admin privileges");
            }
            selectedBranch = null;
        } else {
            selectedBranch = branchId != null ? branchId : BranchReadScope.resolveReadBranchId();
        }
        Object[] sales;
        Object[] credits;
        if (selectedBranch != null) {
            sales = invoiceRepository.sumRegisterByBranchOrNull(
                    tenantId, companyId,
                    List.of(SalesInvoiceStatus.ISSUED, SalesInvoiceStatus.PARTIALLY_PAID, SalesInvoiceStatus.PAID),
                    fiscalYearId, from, to, selectedBranch);
            credits = returnRepository.sumRegisterByBranchOrNull(
                    tenantId, companyId, ReturnStatus.POSTED, fiscalYearId, from, to, selectedBranch);
        } else {
            sales = invoiceRepository.sumRegister(
                    tenantId, companyId,
                    List.of(SalesInvoiceStatus.ISSUED, SalesInvoiceStatus.PARTIALLY_PAID, SalesInvoiceStatus.PAID),
                    fiscalYearId, from, to);
            credits = returnRepository.sumRegister(
                    tenantId, companyId, ReturnStatus.POSTED, fiscalYearId, from, to);
        }

        sales = unwrapAggregateRow(sales);
        credits = unwrapAggregateRow(credits);

        BigDecimal taxableSales = decimalAt(sales, 0);
        BigDecimal exemptSales = decimalAt(sales, 1);
        BigDecimal zeroRatedSales = decimalAt(sales, 2);
        BigDecimal outputVat = decimalAt(sales, 3);
        long invoiceCount = countAt(sales, 4);

        BigDecimal creditTaxable = decimalAt(credits, 0);
        BigDecimal creditVat = decimalAt(credits, 1);
        long creditNoteCount = countAt(credits, 2);

        return new SalesRegisterResponse(
                from, to, invoiceCount, creditNoteCount,
                taxableSales, exemptSales, zeroRatedSales, outputVat,
                creditTaxable, creditVat,
                taxableSales.subtract(creditTaxable),
                outputVat.subtract(creditVat));
    }

    /**
     * Spring Data JPA returns an outer single-element {@code Object[]} wrapping the column
     * {@code Object[]} for scalar aggregate queries declared as returning {@code Object[]}.
     */
    private static Object[] unwrapAggregateRow(Object[] row) {
        if (row != null && row.length == 1 && row[0] instanceof Object[] nested) {
            return nested;
        }
        return row;
    }

    private static BigDecimal decimalAt(Object[] row, int index) {
        if (row == null || index >= row.length || row[index] == null) return BigDecimal.ZERO;
        Object value = row[index];
        return value instanceof BigDecimal decimal ? decimal
                : value instanceof Number number ? new BigDecimal(number.toString()) : BigDecimal.ZERO;
    }

    private static long countAt(Object[] row, int index) {
        return row == null || index >= row.length || !(row[index] instanceof Number number) ? 0L : number.longValue();
    }
}
