package com.erp.business.sales.register;

import com.erp.business.pos.interfaces.integration.PosSalesIntegrationPort;
import com.erp.business.pos.interfaces.integration.PosSalesIntegrationPort.PosSalesRegisterTotals;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.register.dto.SalesRegisterResponse;
import com.erp.business.sales.salesreturn.domain.ReturnStatus;
import com.erp.business.sales.salesreturn.infrastructure.persistence.SalesReturnRepository;
import com.erp.business.sales.shared.security.SalesInvoicePermissions;
import com.erp.platform.security.annotation.RequiresPermission;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Sales register implementation.
 *
 * <p>Sums the issued invoices, un-invoiced completed POS transactions, and posted
 * credit notes in the period, then nets the credits off the sales. Only
 * settled-or-issued invoices and completed POS transactions count as sales;
 * drafts, voided, and cancelled documents are excluded.
 */
@Service
public class SalesRegisterServiceImpl implements SalesRegisterService {

    private final SalesInvoiceRepository invoiceRepository;
    private final SalesReturnRepository returnRepository;

    private BranchScopeGuard branchScopeGuard;
    private PosSalesIntegrationPort posSalesIntegrationPort;
    private BusinessContextAccessor context;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @Autowired(required = false)
    public void setPosSalesIntegrationPort(PosSalesIntegrationPort posSalesIntegrationPort) {
        this.posSalesIntegrationPort = posSalesIntegrationPort;
    }

    @Autowired(required = false)
    public void setContext(BusinessContextAccessor context) {
        this.context = context;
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

        boolean isHoBranch = selectedBranch != null && isHeadOfficeBranch(tenantId, companyId, selectedBranch);
        List<SalesInvoiceStatus> activeStatuses = List.of(
                SalesInvoiceStatus.ISSUED, SalesInvoiceStatus.PARTIALLY_PAID, SalesInvoiceStatus.PAID);

        Object[] sales;
        Object[] credits;
        if (selectedBranch != null) {
            sales = isHoBranch
                    ? invoiceRepository.sumRegisterByHeadOfficeBranch(
                            tenantId, companyId, activeStatuses, fiscalYearId, from, to, selectedBranch)
                    : invoiceRepository.sumRegisterByBranchOrNull(
                            tenantId, companyId, activeStatuses, fiscalYearId, from, to, selectedBranch);
            credits = returnRepository.sumRegisterByBranchOrNull(
                    tenantId, companyId, ReturnStatus.POSTED, fiscalYearId, from, to, selectedBranch);
        } else {
            sales = invoiceRepository.sumRegister(
                    tenantId, companyId, activeStatuses, fiscalYearId, from, to);
            credits = returnRepository.sumRegister(
                    tenantId, companyId, ReturnStatus.POSTED, fiscalYearId, from, to);
        }

        sales = unwrapAggregateRow(sales);
        credits = unwrapAggregateRow(credits);

        PosSalesRegisterTotals posSales = posSalesIntegrationPort != null
                ? posSalesIntegrationPort.sumUninvoicedCompletedRegister(
                        tenantId, companyId, fiscalYearId, from, to, selectedBranch, isHoBranch)
                : PosSalesRegisterTotals.ZERO;
        if (posSales == null) {
            posSales = PosSalesRegisterTotals.ZERO;
        }

        BigDecimal taxableSales = decimalAt(sales, 0).add(nonNull(posSales.taxableSales()));
        BigDecimal exemptSales = decimalAt(sales, 1).add(nonNull(posSales.exemptSales()));
        BigDecimal zeroRatedSales = decimalAt(sales, 2).add(nonNull(posSales.zeroRatedSales()));
        BigDecimal outputVat = decimalAt(sales, 3).add(nonNull(posSales.outputVat()));
        long invoiceCount = countAt(sales, 4) + posSales.transactionCount();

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

    private boolean isHeadOfficeBranch(Long tenantId, Long companyId, Long branchId) {
        if (branchId == null || branchId <= 0) {
            return false;
        }
        if (context != null) {
            return context.isHeadOfficeBranch(tenantId, companyId, branchId);
        }
        BranchContext.BranchSnapshot snapshot = BranchContext.getSnapshot();
        if (snapshot != null && snapshot.matchesScope(tenantId, companyId)) {
            if (snapshot.headOfficeBranchId() != null) {
                return branchId.equals(snapshot.headOfficeBranchId());
            }
            return branchId.equals(snapshot.selectedBranchId()) && snapshot.selectedHeadOffice();
        }
        return false;
    }

    private static BigDecimal nonNull(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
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
