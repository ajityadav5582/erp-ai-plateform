package com.erp.business.procurement.overview;

import com.erp.business.procurement.overview.dto.ProcurementOverviewResponse;
import com.erp.business.procurement.overview.dto.ProcurementOverviewResponse.CurrencyAmount;
import com.erp.business.procurement.overview.dto.ProcurementOverviewResponse.GoodsReceiptSummary;
import com.erp.business.procurement.overview.dto.ProcurementOverviewResponse.PurchaseInvoiceSummary;
import com.erp.business.procurement.overview.dto.ProcurementOverviewResponse.PurchaseOrderSummary;
import com.erp.business.procurement.overview.dto.ProcurementOverviewResponse.PurchaseReturnSummary;
import com.erp.business.procurement.overview.dto.ProcurementOverviewResponse.RequisitionSummary;
import com.erp.business.procurement.overview.dto.ProcurementOverviewResponse.SupplierPaymentSummary;
import com.erp.business.procurement.shared.security.ProcurementPermissions;
import com.erp.business.procurement.shared.security.PurchaseOrderPermissions;
import com.erp.business.procurement.shared.security.PurchaseRequisitionPermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Computes exact SQL-level procurement overview summaries without client-side
 * pagination truncation or cross-currency mixing.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProcurementOverviewServiceImpl implements ProcurementOverviewService {

    private static final int MONEY_SCALE = 4;

    private final JdbcTemplate jdbc;
    private final BusinessContextAccessor context;

    private BranchScopeGuard branchScopeGuard;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @Override
    @RequiresPermission(
            value = {
                    PurchaseRequisitionPermissions.VIEW,
                    PurchaseOrderPermissions.VIEW,
                    ProcurementPermissions.GOODS_RECEIPT_VIEW,
                    ProcurementPermissions.PURCHASE_INVOICE_VIEW,
                    ProcurementPermissions.PURCHASE_RETURN_VIEW,
                    ProcurementPermissions.SUPPLIER_PAYMENT_VIEW
            },
            logical = RequiresPermission.LogicalOperator.OR
    )
    public ProcurementOverviewResponse getOverviewSummary(Long tenantId, Long companyId, Long requestedBranchId) {
        if (tenantId == null || companyId == null) {
            throw new ValidationException("A tenant and company scope are required");
        }

        Long branchId = resolveAuthorizedBranch(requestedBranchId);
        boolean companyWide = branchId == null;
        LocalDate today = LocalDate.now();

        RequisitionSummary requisitions = canViewRequisitions()
                ? loadRequisitionSummary(tenantId, companyId, branchId)
                : RequisitionSummary.unauthorized();

        PurchaseOrderSummary purchaseOrders = hasPermission(PurchaseOrderPermissions.VIEW)
                ? loadPurchaseOrderSummary(tenantId, companyId, branchId, today)
                : PurchaseOrderSummary.unauthorized();

        GoodsReceiptSummary goodsReceipts = hasPermission(ProcurementPermissions.GOODS_RECEIPT_VIEW)
                ? loadGoodsReceiptSummary(tenantId, companyId, branchId)
                : GoodsReceiptSummary.unauthorized();

        PurchaseInvoiceSummary purchaseInvoices = hasPermission(ProcurementPermissions.PURCHASE_INVOICE_VIEW)
                ? loadPurchaseInvoiceSummary(tenantId, companyId, branchId, today)
                : PurchaseInvoiceSummary.unauthorized();

        PurchaseReturnSummary purchaseReturns = canViewReturns()
                ? loadPurchaseReturnSummary(tenantId, companyId, branchId)
                : PurchaseReturnSummary.unauthorized();

        SupplierPaymentSummary supplierPayments = hasPermission(ProcurementPermissions.SUPPLIER_PAYMENT_VIEW)
                ? loadSupplierPaymentSummary(tenantId, companyId, branchId)
                : SupplierPaymentSummary.unauthorized();

        return new ProcurementOverviewResponse(
                branchId,
                companyWide,
                requisitions,
                purchaseOrders,
                goodsReceipts,
                purchaseInvoices,
                purchaseReturns,
                supplierPayments
        );
    }

    private Long resolveAuthorizedBranch(Long requestedBranchId) {
        if (branchScopeGuard != null) {
            return branchScopeGuard.resolveAuthorizedReadBranch(requestedBranchId, true);
        }
        BranchReadScope.BranchReadPolicy policy = BranchReadScope.resolveReadPolicy();
        if (policy instanceof BranchReadScope.BranchReadPolicy.SingleBranch single) {
            if (requestedBranchId != null && !requestedBranchId.equals(single.branchId())) {
                throw new UnauthorizedBranchAccessException(
                        "Branch " + requestedBranchId + " does not match selected branch " + single.branchId());
            }
            return single.branchId();
        }
        if (policy instanceof BranchReadScope.BranchReadPolicy.CompanyWide) {
            return requestedBranchId;
        }
        if (policy instanceof BranchReadScope.BranchReadPolicy.RestrictedBranches restricted) {
            if (requestedBranchId != null) {
                if (!restricted.branchIds().contains(requestedBranchId)) {
                    throw new UnauthorizedBranchAccessException(
                            "User is not authorized for branch " + requestedBranchId);
                }
                return requestedBranchId;
            }
            throw new MissingBranchContextException();
        }
        Long selected = BranchReadScope.resolveReadBranchId();
        if (selected != null) {
            if (requestedBranchId != null && !selected.equals(requestedBranchId)) {
                throw new UnauthorizedBranchAccessException(
                        "Branch " + requestedBranchId + " does not match selected branch " + selected);
            }
            return selected;
        }
        throw new MissingBranchContextException();
    }

    private boolean canViewRequisitions() {
        return hasPermission(PurchaseRequisitionPermissions.VIEW)
                || hasPermission(PurchaseRequisitionPermissions.APPROVE)
                || hasPermission(PurchaseRequisitionPermissions.REJECT);
    }

    private boolean canViewReturns() {
        return hasPermission(ProcurementPermissions.PURCHASE_RETURN_VIEW)
                || hasPermission(ProcurementPermissions.PURCHASE_INVOICE_VIEW);
    }

    private boolean hasPermission(String permission) {
        return context != null && context.hasPermission(permission);
    }

    private RequisitionSummary loadRequisitionSummary(Long tenantId, Long companyId, Long branchId) {
        ScopeFilter scope = scopeWhere("r", tenantId, companyId, branchId);
        Map<String, Object> counts = jdbc.queryForMap(
                "SELECT "
                        + "COUNT(*) AS total_count, "
                        + "COALESCE(SUM(CASE WHEN r.status = 'SUBMITTED' THEN 1 ELSE 0 END), 0) AS pending_count, "
                        + "COALESCE(SUM(CASE WHEN r.status = 'APPROVED' THEN 1 ELSE 0 END), 0) AS approved_count "
                        + "FROM purchase_requisitions r WHERE " + scope.clause(),
                scope.paramsArray()
        );

        List<CurrencyAmount> approvedByCurrency = queryCurrencyTotals(
                "SELECT r.currency AS currency, COALESCE(SUM(r.approved_total_amount), 0) AS amount "
                        + "FROM purchase_requisitions r WHERE " + scope.clause()
                        + " AND r.status = 'APPROVED' GROUP BY r.currency ORDER BY r.currency",
                scope.paramsArray()
        );

        return new RequisitionSummary(
                true,
                toLong(counts.get("total_count")),
                toLong(counts.get("pending_count")),
                toLong(counts.get("approved_count")),
                approvedByCurrency
        );
    }

    private PurchaseOrderSummary loadPurchaseOrderSummary(Long tenantId, Long companyId, Long branchId, LocalDate today) {
        ScopeFilter scope = scopeWhere("o", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>();
        params.add(Date.valueOf(today));
        params.addAll(scope.params());

        Map<String, Object> counts = jdbc.queryForMap(
                "SELECT "
                        + "COUNT(*) AS total_count, "
                        + "COALESCE(SUM(CASE WHEN o.status IN ('APPROVED', 'PARTIALLY_RECEIVED') THEN 1 ELSE 0 END), 0) AS active_count, "
                        + "COALESCE(SUM(CASE WHEN o.status IN ('APPROVED', 'PARTIALLY_RECEIVED') "
                        + "AND (o.total_amount - o.received_amount) > 0 THEN 1 ELSE 0 END), 0) AS awaiting_count, "
                        + "COALESCE(SUM(CASE WHEN o.status IN ('APPROVED', 'PARTIALLY_RECEIVED') "
                        + "AND (o.total_amount - o.received_amount) > 0 "
                        + "AND o.expected_delivery_date IS NOT NULL AND o.expected_delivery_date < ? THEN 1 ELSE 0 END), 0) AS overdue_count "
                        + "FROM purchase_orders o WHERE " + scope.clause(),
                params.toArray()
        );

        return buildPurchaseOrderSummary(counts, tenantId, companyId, branchId);
    }

    private PurchaseOrderSummary buildPurchaseOrderSummary(
            Map<String, Object> counts, Long tenantId, Long companyId, Long branchId) {
        ScopeFilter scope = scopeWhere("o", tenantId, companyId, branchId);
        List<CurrencyAmount> committedByCurrency = queryCurrencyTotals(
                "SELECT o.currency AS currency, COALESCE(SUM(o.total_amount), 0) AS amount "
                        + "FROM purchase_orders o WHERE " + scope.clause()
                        + " AND o.status IN ('APPROVED', 'PARTIALLY_RECEIVED', 'RECEIVED', 'CLOSED') "
                        + "GROUP BY o.currency ORDER BY o.currency",
                scope.paramsArray()
        );

        return new PurchaseOrderSummary(
                true,
                toLong(counts.get("total_count")),
                toLong(counts.get("active_count")),
                toLong(counts.get("awaiting_count")),
                toLong(counts.get("overdue_count")),
                committedByCurrency
        );
    }

    private GoodsReceiptSummary loadGoodsReceiptSummary(Long tenantId, Long companyId, Long branchId) {
        ScopeFilter scope = scopeWhere("r", tenantId, companyId, branchId);
        Map<String, Object> counts = jdbc.queryForMap(
                "SELECT "
                        + "COALESCE(SUM(CASE WHEN r.status = 'POSTED' THEN 1 ELSE 0 END), 0) AS total_count, "
                        + "COALESCE(SUM(CASE WHEN r.status = 'POSTED' AND r.stock_post_status IN ('FAILED', 'PENDING') THEN 1 ELSE 0 END), 0) AS failed_stock_count "
                        + "FROM goods_receipts r WHERE " + scope.clause(),
                scope.paramsArray()
        );

        List<CurrencyAmount> receivedByCurrency = queryCurrencyTotals(
                "SELECT r.currency AS currency, COALESCE(SUM(r.received_amount), 0) AS amount "
                        + "FROM goods_receipts r WHERE " + scope.clause()
                        + " AND r.status = 'POSTED' GROUP BY r.currency ORDER BY r.currency",
                scope.paramsArray()
        );

        return new GoodsReceiptSummary(
                true,
                toLong(counts.get("total_count")),
                toLong(counts.get("failed_stock_count")),
                receivedByCurrency
        );
    }

    private PurchaseInvoiceSummary loadPurchaseInvoiceSummary(Long tenantId, Long companyId, Long branchId, LocalDate today) {
        ScopeFilter scope = scopeWhere("i", tenantId, companyId, branchId);
        Date over180Cutoff = Date.valueOf(today.minusDays(180));
        List<Object> countParams = new ArrayList<>();
        countParams.add(Date.valueOf(today));
        countParams.add(over180Cutoff);
        countParams.addAll(scope.params());

        Map<String, Object> counts = jdbc.queryForMap(
                "SELECT "
                        + "COALESCE(SUM(CASE WHEN i.status <> 'CANCELLED' THEN 1 ELSE 0 END), 0) AS total_count, "
                        + "COALESCE(SUM(CASE WHEN i.status IN ('APPROVED', 'PARTIALLY_PAID') AND i.balance_amount > 0 THEN 1 ELSE 0 END), 0) AS unpaid_count, "
                        + "COALESCE(SUM(CASE WHEN i.status IN ('APPROVED', 'PARTIALLY_PAID') AND i.balance_amount > 0 "
                        + "AND i.due_date IS NOT NULL AND i.due_date < ? THEN 1 ELSE 0 END), 0) AS overdue_count, "
                        + "COALESCE(SUM(CASE WHEN i.status IN ('APPROVED', 'PARTIALLY_PAID') AND i.balance_amount > 0 "
                        + "AND COALESCE(i.due_date, i.invoice_date) < ? THEN 1 ELSE 0 END), 0) AS over_180_count "
                        + "FROM purchase_invoices i WHERE " + scope.clause(),
                countParams.toArray()
        );

        List<CurrencyAmount> unpaidByCurrency = queryCurrencyTotals(
                "SELECT i.currency AS currency, COALESCE(SUM(i.balance_amount), 0) AS amount "
                        + "FROM purchase_invoices i WHERE " + scope.clause()
                        + " AND i.status IN ('APPROVED', 'PARTIALLY_PAID') AND i.balance_amount > 0 "
                        + "GROUP BY i.currency ORDER BY i.currency",
                scope.paramsArray()
        );

        List<Object> overdueParams = new ArrayList<>(scope.params());
        overdueParams.add(Date.valueOf(today));
        List<CurrencyAmount> overdueByCurrency = queryCurrencyTotals(
                "SELECT i.currency AS currency, COALESCE(SUM(i.balance_amount), 0) AS amount "
                        + "FROM purchase_invoices i WHERE " + scope.clause()
                        + " AND i.status IN ('APPROVED', 'PARTIALLY_PAID') AND i.balance_amount > 0 "
                        + "AND i.due_date IS NOT NULL AND i.due_date < ? "
                        + "GROUP BY i.currency ORDER BY i.currency",
                overdueParams.toArray()
        );

        List<Object> over180Params = new ArrayList<>(scope.params());
        over180Params.add(over180Cutoff);
        List<CurrencyAmount> over180ByCurrency = queryCurrencyTotals(
                "SELECT i.currency AS currency, COALESCE(SUM(i.balance_amount), 0) AS amount "
                        + "FROM purchase_invoices i WHERE " + scope.clause()
                        + " AND i.status IN ('APPROVED', 'PARTIALLY_PAID') AND i.balance_amount > 0 "
                        + "AND COALESCE(i.due_date, i.invoice_date) < ? "
                        + "GROUP BY i.currency ORDER BY i.currency",
                over180Params.toArray()
        );

        return new PurchaseInvoiceSummary(
                true,
                toLong(counts.get("total_count")),
                toLong(counts.get("unpaid_count")),
                toLong(counts.get("overdue_count")),
                toLong(counts.get("over_180_count")),
                unpaidByCurrency,
                overdueByCurrency,
                over180ByCurrency
        );
    }

    private PurchaseReturnSummary loadPurchaseReturnSummary(Long tenantId, Long companyId, Long branchId) {
        ScopeFilter scope = scopeWhere("pr", tenantId, companyId, branchId);
        Map<String, Object> counts = jdbc.queryForMap(
                "SELECT "
                        + "COALESCE(SUM(CASE WHEN pr.status <> 'CANCELLED' THEN 1 ELSE 0 END), 0) AS total_count, "
                        + "COALESCE(SUM(CASE WHEN pr.status IN ('DRAFT', 'APPROVED') THEN 1 ELSE 0 END), 0) AS pending_count, "
                        + "COALESCE(SUM(CASE WHEN pr.status = 'POSTED' AND pr.stock_post_status IN ('FAILED', 'PENDING') THEN 1 ELSE 0 END), 0) AS failed_stock_count "
                        + "FROM purchase_returns pr WHERE " + scope.clause(),
                scope.paramsArray()
        );

        List<CurrencyAmount> postedByCurrency = queryCurrencyTotals(
                "SELECT pr.currency AS currency, COALESCE(SUM(pr.total_amount), 0) AS amount "
                        + "FROM purchase_returns pr WHERE " + scope.clause()
                        + " AND pr.status = 'POSTED' GROUP BY pr.currency ORDER BY pr.currency",
                scope.paramsArray()
        );

        return new PurchaseReturnSummary(
                true,
                toLong(counts.get("total_count")),
                toLong(counts.get("pending_count")),
                toLong(counts.get("failed_stock_count")),
                postedByCurrency
        );
    }

    private SupplierPaymentSummary loadSupplierPaymentSummary(Long tenantId, Long companyId, Long branchId) {
        ScopeFilter scope = scopeWhere("sp", tenantId, companyId, branchId);
        Map<String, Object> counts = jdbc.queryForMap(
                "SELECT COALESCE(SUM(CASE WHEN sp.status = 'POSTED' THEN 1 ELSE 0 END), 0) AS posted_count "
                        + "FROM supplier_payments sp WHERE " + scope.clause(),
                scope.paramsArray()
        );

        List<CurrencyAmount> paidByCurrency = queryCurrencyTotals(
                "SELECT sp.currency AS currency, COALESCE(SUM(sp.amount), 0) AS amount "
                        + "FROM supplier_payments sp WHERE " + scope.clause()
                        + " AND sp.status = 'POSTED' GROUP BY sp.currency ORDER BY sp.currency",
                scope.paramsArray()
        );

        List<CurrencyAmount> advanceByCurrency = queryCurrencyTotals(
                "SELECT sp.currency AS currency, COALESCE(SUM(sp.unallocated_amount), 0) AS amount "
                        + "FROM supplier_payments sp WHERE " + scope.clause()
                        + " AND sp.status = 'POSTED' AND sp.unallocated_amount > 0 "
                        + "GROUP BY sp.currency ORDER BY sp.currency",
                scope.paramsArray()
        );

        return new SupplierPaymentSummary(
                true,
                toLong(counts.get("posted_count")),
                paidByCurrency,
                advanceByCurrency
        );
    }

    private List<CurrencyAmount> queryCurrencyTotals(String sql, Object[] params) {
        return jdbc.query(sql, (rs, rowNum) -> {
            String currency = rs.getString("currency");
            BigDecimal raw = rs.getBigDecimal("amount");
            BigDecimal amount = (raw != null ? raw : BigDecimal.ZERO).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            return new CurrencyAmount(currency != null && !currency.isBlank() ? currency : "NPR", amount);
        }, params);
    }

    private ScopeFilter scopeWhere(String alias, Long tenantId, Long companyId, Long branchId) {
        StringBuilder clause = new StringBuilder(alias)
                .append(".tenant_id = ? AND ")
                .append(alias)
                .append(".company_id = ?");
        List<Object> params = new ArrayList<>(3);
        params.add(tenantId);
        params.add(companyId);
        if (branchId != null) {
            clause.append(" AND (").append(alias).append(".branch_id IS NULL OR ")
                    .append(alias).append(".branch_id = ?)");
            params.add(branchId);
        }
        return new ScopeFilter(clause.toString(), params);
    }

    private static long toLong(Object value) {
        if (value instanceof Number num) {
            return num.longValue();
        }
        if (value == null) {
            return 0L;
        }
        return Long.parseLong(value.toString());
    }

    private record ScopeFilter(String clause, List<Object> params) {
        Object[] paramsArray() {
            return params.toArray();
        }
    }
}
