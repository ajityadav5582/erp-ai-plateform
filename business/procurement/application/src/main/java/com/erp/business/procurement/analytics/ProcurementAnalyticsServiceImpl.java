package com.erp.business.procurement.analytics;

import com.erp.business.procurement.analytics.ProcurementAnalyticsSupport.ScopeFilter;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.AgingApprovalException;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.AuthorizedSections;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.CurrencyAmount;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.CycleEfficiencyKpi;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.FailedStockPostException;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.KpiSummary;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.LifecycleStage;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.OpenCommitmentKpi;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.OverdueInvoiceException;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.OverduePoException;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.ProcurementExceptionsResponse;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.ProcurementTrendAnalyticsResponse;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.SnapshotPayableKpi;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.SpendFlowBucket;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.TrendKpiMetric;
import com.erp.business.procurement.shared.security.ProcurementPermissions;
import com.erp.business.procurement.shared.security.PurchaseOrderPermissions;
import com.erp.business.procurement.shared.security.PurchaseRequisitionPermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;

import static com.erp.business.procurement.analytics.ProcurementAnalyticsSupport.*;

/**
 * Computes branch-isolated, multi-currency procurement trend series, lifecycle conversion
 * funnels, cycle efficiency KPIs, and operational exception queues via indexed SQL queries.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class ProcurementAnalyticsServiceImpl implements ProcurementAnalyticsService {

    private static final int MAX_EXCEPTION_LIMIT = 50;

    private static final DateTimeFormatter AD_MONTH_LABEL = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter WEEK_LABEL = DateTimeFormatter.ofPattern("MMM dd", Locale.ENGLISH);
    private static final String[] BS_MONTH_NAMES = {
            "", "Baisakh", "Jestha", "Ashadh", "Shrawan", "Bhadra", "Ashwin",
            "Kartik", "Mangsir", "Poush", "Magh", "Falgun", "Chaitra"
    };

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
    public ProcurementTrendAnalyticsResponse getTrendAnalytics(
            Long tenantId,
            Long companyId,
            LocalDate from,
            LocalDate to,
            AnalyticsGranularity granularity,
            Long requestedBranchId,
            boolean companyWide,
            String currency
    ) {
        requireTenantCompany(tenantId, companyId);

        LocalDate today = LocalDate.now();
        LocalDate resolvedTo = to != null ? to : today;
        LocalDate resolvedFrom = from != null ? from : resolvedTo.minusMonths(5).withDayOfMonth(1);
        validateDateWindow(resolvedFrom, resolvedTo);

        AnalyticsGranularity resolvedGranularity = granularity != null ? granularity : AnalyticsGranularity.BS_MONTH;
        Long branchId = resolveBranchFilter(branchScopeGuard, requestedBranchId, companyWide);
        boolean isCompanyWide = branchId == null;

        long spanDays = ChronoUnit.DAYS.between(resolvedFrom, resolvedTo) + 1;
        LocalDate previousTo = resolvedFrom.minusDays(1);
        LocalDate previousFrom = previousTo.minusDays(spanDays - 1);

        AuthorizedSections sections = resolveAuthorizedSections(context);

        DailyWindowData poData = sections.purchaseOrders()
                ? loadDailyWindow(
                        "purchase_orders", "o", "order_date", "total_amount",
                        "o.status IN ('APPROVED', 'PARTIALLY_RECEIVED', 'RECEIVED', 'CLOSED')",
                        tenantId, companyId, branchId, previousFrom, resolvedTo)
                : DailyWindowData.empty();

        DailyWindowData grnData = sections.goodsReceipts()
                ? loadDailyWindow(
                        "goods_receipts", "gr", "receipt_date", "received_amount",
                        "gr.status = 'POSTED'",
                        tenantId, companyId, branchId, previousFrom, resolvedTo)
                : DailyWindowData.empty();

        DailyWindowData invoiceData = sections.purchaseInvoices()
                ? loadDailyWindow(
                        "purchase_invoices", "pi", "invoice_date", "total_amount",
                        "pi.status <> 'CANCELLED'",
                        tenantId, companyId, branchId, previousFrom, resolvedTo)
                : DailyWindowData.empty();

        DailyWindowData paymentData = sections.supplierPayments()
                ? loadDailyWindow(
                        "supplier_payments", "sp", "payment_date", "amount",
                        "sp.status = 'POSTED'",
                        tenantId, companyId, branchId, previousFrom, resolvedTo)
                : DailyWindowData.empty();

        DailyWindowData returnData = sections.purchaseReturns()
                ? loadDailyWindow(
                        "purchase_returns", "pr", "return_date", "total_amount",
                        "pr.status = 'POSTED'",
                        tenantId, companyId, branchId, previousFrom, resolvedTo)
                : DailyWindowData.empty();

        PrWindowSummary prSummary = sections.requisitions()
                ? loadPrWindowSummary(tenantId, companyId, branchId, resolvedFrom, resolvedTo)
                : PrWindowSummary.empty();

        OpenCommitmentKpi openCommitments = sections.purchaseOrders()
                ? loadOpenCommitments(tenantId, companyId, branchId, today)
                : OpenCommitmentKpi.unauthorized();

        SnapshotPayableKpi payablesSnapshot = (sections.purchaseInvoices() || sections.supplierPayments())
                ? loadPayablesSnapshot(tenantId, companyId, branchId, today, sections)
                : SnapshotPayableKpi.unauthorized();

        CycleEfficiencyKpi cycleEfficiency = (sections.requisitions() || sections.purchaseOrders() || sections.goodsReceipts())
                ? loadCycleEfficiency(tenantId, companyId, branchId, resolvedFrom, resolvedTo, sections)
                : CycleEfficiencyKpi.unauthorized();

        List<String> availableCurrencies = collectCurrencies(
                poData, grnData, invoiceData, paymentData, returnData, openCommitments, payablesSnapshot);
        String chartCurrency = resolveChartCurrency(currency, availableCurrencies);

        TrendKpiMetric invoicedKpi = toTrendKpi(sections.purchaseInvoices(), invoiceData, resolvedFrom, chartCurrency);
        TrendKpiMetric poKpi = toTrendKpi(sections.purchaseOrders(), poData, resolvedFrom, chartCurrency);
        TrendKpiMetric grnKpi = toTrendKpi(sections.goodsReceipts(), grnData, resolvedFrom, chartCurrency);
        TrendKpiMetric paymentKpi = toTrendKpi(sections.supplierPayments(), paymentData, resolvedFrom, chartCurrency);
        TrendKpiMetric returnKpi = toTrendKpi(sections.purchaseReturns(), returnData, resolvedFrom, chartCurrency);

        KpiSummary kpiSummary = new KpiSummary(
                invoicedKpi, poKpi, grnKpi, paymentKpi, returnKpi,
                openCommitments, payablesSnapshot, cycleEfficiency
        );

        List<SpendFlowBucket> series = buildSpendFlowSeries(
                resolvedFrom, resolvedTo, resolvedGranularity, chartCurrency,
                poData, grnData, invoiceData, paymentData, returnData);

        List<LifecycleStage> funnel = buildLifecycleFunnel(
                sections, prSummary, poKpi, grnKpi, invoicedKpi, paymentKpi, cycleEfficiency);

        return new ProcurementTrendAnalyticsResponse(
                resolvedFrom,
                resolvedTo,
                previousFrom,
                previousTo,
                resolvedGranularity,
                branchId,
                isCompanyWide,
                chartCurrency,
                availableCurrencies,
                sections,
                kpiSummary,
                series,
                funnel
        );
    }

    @Override
    @RequiresPermission(
            value = {
                    PurchaseRequisitionPermissions.VIEW,
                    PurchaseOrderPermissions.VIEW,
                    ProcurementPermissions.GOODS_RECEIPT_VIEW,
                    ProcurementPermissions.PURCHASE_INVOICE_VIEW,
                    ProcurementPermissions.PURCHASE_RETURN_VIEW
            },
            logical = RequiresPermission.LogicalOperator.OR
    )
    public ProcurementExceptionsResponse getExceptions(
            Long tenantId,
            Long companyId,
            Long requestedBranchId,
            boolean companyWide,
            int limit
    ) {
        requireTenantCompany(tenantId, companyId);

        int boundedLimit = Math.max(1, Math.min(limit, MAX_EXCEPTION_LIMIT));
        Long branchId = resolveBranchFilter(branchScopeGuard, requestedBranchId, companyWide);
        boolean isCompanyWide = branchId == null;
        LocalDate today = LocalDate.now();
        AuthorizedSections sections = resolveAuthorizedSections(context);

        List<OverduePoException> overdueDeliveries = sections.purchaseOrders()
                ? loadOverdueDeliveries(tenantId, companyId, branchId, today, boundedLimit)
                : List.of();

        List<OverdueInvoiceException> overdueInvoices = sections.purchaseInvoices()
                ? loadOverdueInvoices(tenantId, companyId, branchId, today, boundedLimit)
                : List.of();

        List<FailedStockPostException> failedStockPosts = (sections.goodsReceipts() || sections.purchaseReturns())
                ? loadFailedStockPosts(tenantId, companyId, branchId, boundedLimit, sections)
                : List.of();

        List<AgingApprovalException> agingApprovals = sections.requisitions()
                ? loadAgingApprovals(tenantId, companyId, branchId, boundedLimit)
                : List.of();

        return new ProcurementExceptionsResponse(
                branchId,
                isCompanyWide,
                sections,
                overdueDeliveries,
                overdueInvoices,
                failedStockPosts,
                agingApprovals
        );
    }

    private DailyWindowData loadDailyWindow(
            String table,
            String alias,
            String dateColumn,
            String amountColumn,
            String extraPredicate,
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate windowFrom,
            LocalDate windowTo
    ) {
        ScopeFilter scope = scopeWhere(alias, tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(scope.params());
        params.add(Date.valueOf(windowFrom));
        params.add(Date.valueOf(windowTo));

        String sql = "SELECT " + alias + "." + dateColumn + " AS doc_date, "
                + alias + ".currency AS currency, "
                + "COUNT(*) AS doc_count, "
                + "COALESCE(SUM(" + alias + "." + amountColumn + "), 0) AS total_amount "
                + "FROM " + table + " " + alias + " "
                + "WHERE " + scope.clause()
                + " AND " + extraPredicate
                + " AND " + alias + "." + dateColumn + " BETWEEN ? AND ? "
                + "GROUP BY " + alias + "." + dateColumn + ", " + alias + ".currency "
                + "ORDER BY " + alias + "." + dateColumn + " ASC";

        List<DailyEntry> rows = jdbc.query(sql, (rs, rowNum) -> new DailyEntry(
                toLocalDate(rs.getObject("doc_date")),
                normalizeCurrency(rs.getString("currency")),
                rs.getLong("doc_count"),
                scaleMoney(rs.getBigDecimal("total_amount"))
        ), params.toArray());

        return new DailyWindowData(rows);
    }

    private PrWindowSummary loadPrWindowSummary(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate from,
            LocalDate to
    ) {
        ScopeFilter scope = scopeWhere("r", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(scope.params());
        params.add(Date.valueOf(from));
        params.add(Date.valueOf(to));

        String sql = "SELECT r.status AS status, r.currency AS currency, "
                + "COUNT(*) AS doc_count, "
                + "COALESCE(SUM(CASE WHEN r.status IN ('APPROVED', 'CONVERTED_TO_PO') "
                + "THEN r.approved_total_amount ELSE r.estimated_total_amount END), 0) AS total_amount "
                + "FROM purchase_requisitions r "
                + "WHERE " + scope.clause()
                + " AND r.status <> 'CANCELLED' "
                + "AND r.request_date BETWEEN ? AND ? "
                + "GROUP BY r.status, r.currency";

        long raisedCount = 0;
        long approvedCount = 0;
        Map<String, BigDecimal> raisedTotals = new TreeMap<>();
        Map<String, BigDecimal> approvedTotals = new TreeMap<>();

        List<Map<String, Object>> rows = jdbc.queryForList(sql, params.toArray());
        for (Map<String, Object> row : rows) {
            String status = str(row.get("status"));
            String currency = normalizeCurrency(str(row.get("currency")));
            long count = toLong(row.get("doc_count"));
            BigDecimal amount = toMoney(row.get("total_amount"));

            raisedCount += count;
            raisedTotals.merge(currency, amount, BigDecimal::add);
            if ("APPROVED".equals(status) || "CONVERTED_TO_PO".equals(status)) {
                approvedCount += count;
                approvedTotals.merge(currency, amount, BigDecimal::add);
            }
        }

        return new PrWindowSummary(
                raisedCount,
                approvedCount,
                toCurrencyList(raisedTotals),
                toCurrencyList(approvedTotals)
        );
    }

    private OpenCommitmentKpi loadOpenCommitments(Long tenantId, Long companyId, Long branchId, LocalDate today) {
        ScopeFilter scope = scopeWhere("o", tenantId, companyId, branchId);
        List<Object> countParams = new ArrayList<>();
        countParams.add(Date.valueOf(today));
        countParams.addAll(scope.params());

        Map<String, Object> counts = jdbc.queryForMap(
                "SELECT "
                        + "COUNT(*) AS open_count, "
                        + "COALESCE(SUM(CASE WHEN o.expected_delivery_date IS NOT NULL AND o.expected_delivery_date < ? "
                        + "THEN 1 ELSE 0 END), 0) AS overdue_count "
                        + "FROM purchase_orders o "
                        + "WHERE " + scope.clause()
                        + " AND o.status IN ('APPROVED', 'PARTIALLY_RECEIVED') "
                        + "AND (o.total_amount - o.received_amount) > 0",
                countParams.toArray()
        );

        List<CurrencyAmount> openByCurrency = queryCurrencyTotals(
                "SELECT o.currency AS currency, COALESCE(SUM(o.total_amount - o.received_amount), 0) AS amount "
                        + "FROM purchase_orders o WHERE " + scope.clause()
                        + " AND o.status IN ('APPROVED', 'PARTIALLY_RECEIVED') "
                        + "AND (o.total_amount - o.received_amount) > 0 "
                        + "GROUP BY o.currency ORDER BY o.currency",
                scope.paramsArray()
        );

        return new OpenCommitmentKpi(
                true,
                toLong(counts.get("open_count")),
                toLong(counts.get("overdue_count")),
                openByCurrency
        );
    }

    private SnapshotPayableKpi loadPayablesSnapshot(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate today,
            AuthorizedSections sections
    ) {
        long unpaidCount = 0;
        long overdueCount = 0;
        long over180Count = 0;
        List<CurrencyAmount> unpaidByCurrency = List.of();
        List<CurrencyAmount> overdueByCurrency = List.of();
        List<CurrencyAmount> over180ByCurrency = List.of();
        List<CurrencyAmount> advanceByCurrency = List.of();

        if (sections.purchaseInvoices()) {
            ScopeFilter invScope = scopeWhere("pi", tenantId, companyId, branchId);
            Date over180Cutoff = Date.valueOf(today.minusDays(180));
            List<Object> countParams = new ArrayList<>();
            countParams.add(Date.valueOf(today));
            countParams.add(over180Cutoff);
            countParams.addAll(invScope.params());

            Map<String, Object> counts = jdbc.queryForMap(
                    "SELECT COUNT(*) AS unpaid_count, "
                            + "COALESCE(SUM(CASE WHEN pi.due_date IS NOT NULL AND pi.due_date < ? THEN 1 ELSE 0 END), 0) AS overdue_count, "
                            + "COALESCE(SUM(CASE WHEN COALESCE(pi.due_date, pi.invoice_date) < ? THEN 1 ELSE 0 END), 0) AS over_180_count "
                            + "FROM purchase_invoices pi WHERE " + invScope.clause()
                            + " AND pi.status IN ('APPROVED', 'PARTIALLY_PAID') AND pi.balance_amount > 0",
                    countParams.toArray()
            );
            unpaidCount = toLong(counts.get("unpaid_count"));
            overdueCount = toLong(counts.get("overdue_count"));
            over180Count = toLong(counts.get("over_180_count"));

            unpaidByCurrency = queryCurrencyTotals(
                    "SELECT pi.currency AS currency, COALESCE(SUM(pi.balance_amount), 0) AS amount "
                            + "FROM purchase_invoices pi WHERE " + invScope.clause()
                            + " AND pi.status IN ('APPROVED', 'PARTIALLY_PAID') AND pi.balance_amount > 0 "
                            + "GROUP BY pi.currency ORDER BY pi.currency",
                    invScope.paramsArray()
            );

            List<Object> overdueParams = new ArrayList<>(invScope.params());
            overdueParams.add(Date.valueOf(today));
            overdueByCurrency = queryCurrencyTotals(
                    "SELECT pi.currency AS currency, COALESCE(SUM(pi.balance_amount), 0) AS amount "
                            + "FROM purchase_invoices pi WHERE " + invScope.clause()
                            + " AND pi.status IN ('APPROVED', 'PARTIALLY_PAID') AND pi.balance_amount > 0 "
                            + "AND pi.due_date IS NOT NULL AND pi.due_date < ? "
                            + "GROUP BY pi.currency ORDER BY pi.currency",
                    overdueParams.toArray()
            );

            List<Object> over180Params = new ArrayList<>(invScope.params());
            over180Params.add(over180Cutoff);
            over180ByCurrency = queryCurrencyTotals(
                    "SELECT pi.currency AS currency, COALESCE(SUM(pi.balance_amount), 0) AS amount "
                            + "FROM purchase_invoices pi WHERE " + invScope.clause()
                            + " AND pi.status IN ('APPROVED', 'PARTIALLY_PAID') AND pi.balance_amount > 0 "
                            + "AND COALESCE(pi.due_date, pi.invoice_date) < ? "
                            + "GROUP BY pi.currency ORDER BY pi.currency",
                    over180Params.toArray()
            );
        }

        if (sections.supplierPayments()) {
            ScopeFilter payScope = scopeWhere("sp", tenantId, companyId, branchId);
            advanceByCurrency = queryCurrencyTotals(
                    "SELECT sp.currency AS currency, COALESCE(SUM(sp.unallocated_amount), 0) AS amount "
                            + "FROM supplier_payments sp WHERE " + payScope.clause()
                            + " AND sp.status = 'POSTED' AND sp.unallocated_amount > 0 "
                            + "GROUP BY sp.currency ORDER BY sp.currency",
                    payScope.paramsArray()
            );
        }

        return new SnapshotPayableKpi(
                true,
                unpaidCount,
                overdueCount,
                over180Count,
                unpaidByCurrency,
                overdueByCurrency,
                over180ByCurrency,
                advanceByCurrency
        );
    }

    private CycleEfficiencyKpi loadCycleEfficiency(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate from,
            LocalDate to,
            AuthorizedSections sections
    ) {
        long pendingApprovals = 0;
        Double avgApprovalHours = null;
        Double avgPrToPoDays = null;
        Double avgPoToGrnDays = null;
        Double onTimeDeliveryPercent = null;

        if (sections.requisitions()) {
            ScopeFilter scope = scopeWhere("r", tenantId, companyId, branchId);
            Map<String, Object> pendingRow = jdbc.queryForMap(
                    "SELECT COUNT(*) AS pending_count FROM purchase_requisitions r "
                            + "WHERE " + scope.clause() + " AND r.status = 'SUBMITTED'",
                    scope.paramsArray()
            );
            pendingApprovals = toLong(pendingRow.get("pending_count"));

            List<Object> prParams = new ArrayList<>(scope.params());
            prParams.add(Date.valueOf(from));
            prParams.add(Date.valueOf(to));
            List<Map<String, Object>> approvedStamps = jdbc.queryForList(
                    "SELECT r.submitted_at, r.approved_at FROM purchase_requisitions r "
                            + "WHERE " + scope.clause()
                            + " AND r.submitted_at IS NOT NULL AND r.approved_at IS NOT NULL "
                            + "AND r.request_date BETWEEN ? AND ?",
                    prParams.toArray()
            );
            avgApprovalHours = averagePositiveHours(approvedStamps, "submitted_at", "approved_at");
        }

        if (sections.purchaseOrders()) {
            ScopeFilter poScope = scopeWhere("o", tenantId, companyId, branchId);
            List<Object> poParams = new ArrayList<>(poScope.params());
            poParams.add(Date.valueOf(from));
            poParams.add(Date.valueOf(to));
            List<Map<String, Object>> poConversions = jdbc.queryForList(
                    "SELECT r.request_date AS start_date, o.order_date AS end_date "
                            + "FROM purchase_orders o "
                            + "JOIN purchase_requisitions r "
                            + "ON r.id = o.source_purchase_requisition_id "
                            + "AND r.tenant_id = o.tenant_id AND r.company_id = o.company_id "
                            + "WHERE " + poScope.clause()
                            + " AND o.status <> 'CANCELLED' AND o.order_date BETWEEN ? AND ?",
                    poParams.toArray()
            );
            avgPrToPoDays = averageNonNegativeDays(poConversions, "start_date", "end_date");
        }

        if (sections.goodsReceipts()) {
            ScopeFilter grScope = scopeWhere("gr", tenantId, companyId, branchId);
            List<Object> grParams = new ArrayList<>(grScope.params());
            grParams.add(Date.valueOf(from));
            grParams.add(Date.valueOf(to));
            List<Map<String, Object>> receiptRows = jdbc.queryForList(
                    "SELECT o.order_date AS order_date, o.expected_delivery_date AS expected_date, "
                            + "gr.receipt_date AS receipt_date "
                            + "FROM goods_receipts gr "
                            + "JOIN purchase_orders o ON o.id = gr.purchase_order_id "
                            + "AND o.tenant_id = gr.tenant_id AND o.company_id = gr.company_id "
                            + "WHERE " + grScope.clause()
                            + " AND gr.status = 'POSTED' AND gr.receipt_date BETWEEN ? AND ?",
                    grParams.toArray()
            );
            avgPoToGrnDays = averageNonNegativeDays(receiptRows, "order_date", "receipt_date");

            long withExpected = 0;
            long onTime = 0;
            for (Map<String, Object> row : receiptRows) {
                LocalDate expected = toLocalDate(row.get("expected_date"));
                LocalDate received = toLocalDate(row.get("receipt_date"));
                if (expected != null && received != null) {
                    withExpected++;
                    if (!received.isAfter(expected)) {
                        onTime++;
                    }
                }
            }
            if (withExpected > 0) {
                onTimeDeliveryPercent = round1(((double) onTime * 100.0) / withExpected);
            }
        }

        return new CycleEfficiencyKpi(
                true, pendingApprovals, avgApprovalHours, avgPrToPoDays, avgPoToGrnDays, onTimeDeliveryPercent);
    }

    private List<OverduePoException> loadOverdueDeliveries(
            Long tenantId, Long companyId, Long branchId, LocalDate today, int limit) {
        ScopeFilter scope = scopeWhere("o", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(scope.params());
        params.add(Date.valueOf(today));
        params.add(limit);

        String sql = "SELECT o.id, o.po_number, o.supplier_name, o.order_date, o.expected_delivery_date, "
                + "o.currency, o.total_amount, (o.total_amount - o.received_amount) AS outstanding_amount, o.status "
                + "FROM purchase_orders o "
                + "WHERE " + scope.clause()
                + " AND o.status IN ('APPROVED', 'PARTIALLY_RECEIVED') "
                + "AND (o.total_amount - o.received_amount) > 0 "
                + "AND o.expected_delivery_date IS NOT NULL AND o.expected_delivery_date < ? "
                + "ORDER BY o.expected_delivery_date ASC, o.id ASC LIMIT ?";

        return jdbc.query(sql, (rs, rowNum) -> {
            LocalDate expected = toLocalDate(rs.getObject("expected_delivery_date"));
            long daysOverdue = expected != null ? Math.max(0, ChronoUnit.DAYS.between(expected, today)) : 0;
            return new OverduePoException(
                    rs.getLong("id"),
                    rs.getString("po_number"),
                    rs.getString("supplier_name"),
                    toLocalDate(rs.getObject("order_date")),
                    expected,
                    daysOverdue,
                    normalizeCurrency(rs.getString("currency")),
                    scaleMoney(rs.getBigDecimal("total_amount")),
                    scaleMoney(rs.getBigDecimal("outstanding_amount")),
                    rs.getString("status")
            );
        }, params.toArray());
    }

    private List<OverdueInvoiceException> loadOverdueInvoices(
            Long tenantId, Long companyId, Long branchId, LocalDate today, int limit) {
        ScopeFilter scope = scopeWhere("pi", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(scope.params());
        params.add(Date.valueOf(today));
        params.add(limit);

        String sql = "SELECT pi.id, pi.invoice_number, pi.supplier_name, pi.invoice_date, pi.due_date, "
                + "pi.currency, pi.total_amount, pi.balance_amount, pi.status "
                + "FROM purchase_invoices pi "
                + "WHERE " + scope.clause()
                + " AND pi.status IN ('APPROVED', 'PARTIALLY_PAID') AND pi.balance_amount > 0 "
                + "AND pi.due_date IS NOT NULL AND pi.due_date < ? "
                + "ORDER BY pi.due_date ASC, pi.id ASC LIMIT ?";

        return jdbc.query(sql, (rs, rowNum) -> {
            LocalDate dueDate = toLocalDate(rs.getObject("due_date"));
            long daysOverdue = dueDate != null ? Math.max(0, ChronoUnit.DAYS.between(dueDate, today)) : 0;
            return new OverdueInvoiceException(
                    rs.getLong("id"),
                    rs.getString("invoice_number"),
                    rs.getString("supplier_name"),
                    toLocalDate(rs.getObject("invoice_date")),
                    dueDate,
                    daysOverdue,
                    normalizeCurrency(rs.getString("currency")),
                    scaleMoney(rs.getBigDecimal("total_amount")),
                    scaleMoney(rs.getBigDecimal("balance_amount")),
                    rs.getString("status")
            );
        }, params.toArray());
    }

    private List<FailedStockPostException> loadFailedStockPosts(
            Long tenantId, Long companyId, Long branchId, int limit, AuthorizedSections sections) {
        List<FailedStockPostException> combined = new ArrayList<>();

        if (sections.goodsReceipts()) {
            ScopeFilter grScope = scopeWhere("gr", tenantId, companyId, branchId);
            List<Object> params = new ArrayList<>(grScope.params());
            params.add(limit);
            String sql = "SELECT gr.id, gr.grn_number, gr.receipt_date, gr.supplier_name, gr.warehouse_name, "
                    + "gr.stock_post_status, gr.stock_post_error "
                    + "FROM goods_receipts gr "
                    + "WHERE " + grScope.clause()
                    + " AND gr.status = 'POSTED' AND gr.stock_post_status IN ('FAILED', 'PENDING') "
                    + "ORDER BY gr.receipt_date DESC, gr.id DESC LIMIT ?";
            combined.addAll(jdbc.query(sql, (rs, rowNum) -> new FailedStockPostException(
                    "GOODS_RECEIPT",
                    rs.getLong("id"),
                    rs.getString("grn_number"),
                    toLocalDate(rs.getObject("receipt_date")),
                    rs.getString("supplier_name"),
                    rs.getString("warehouse_name"),
                    rs.getString("stock_post_status"),
                    rs.getString("stock_post_error")
            ), params.toArray()));
        }

        if (sections.purchaseReturns()) {
            ScopeFilter prScope = scopeWhere("pr", tenantId, companyId, branchId);
            List<Object> params = new ArrayList<>(prScope.params());
            params.add(limit);
            String sql = "SELECT pr.id, pr.debit_note_number, pr.return_date, pr.supplier_name, pr.warehouse_name, "
                    + "pr.stock_post_status, pr.stock_post_error "
                    + "FROM purchase_returns pr "
                    + "WHERE " + prScope.clause()
                    + " AND pr.status = 'POSTED' AND pr.stock_post_status IN ('FAILED', 'PENDING') "
                    + "ORDER BY pr.return_date DESC, pr.id DESC LIMIT ?";
            combined.addAll(jdbc.query(sql, (rs, rowNum) -> new FailedStockPostException(
                    "PURCHASE_RETURN",
                    rs.getLong("id"),
                    rs.getString("debit_note_number"),
                    toLocalDate(rs.getObject("return_date")),
                    rs.getString("supplier_name"),
                    rs.getString("warehouse_name"),
                    rs.getString("stock_post_status"),
                    rs.getString("stock_post_error")
            ), params.toArray()));
        }

        combined.sort(Comparator.comparing(
                FailedStockPostException::documentDate,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return combined.size() > limit ? combined.subList(0, limit) : combined;
    }

    private List<AgingApprovalException> loadAgingApprovals(
            Long tenantId, Long companyId, Long branchId, int limit) {
        ScopeFilter scope = scopeWhere("r", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(scope.params());
        params.add(limit);
        Instant now = Instant.now();

        String sql = "SELECT r.id, r.pr_number, r.branch_id, r.priority, r.submitted_at, "
                + "r.currency, r.estimated_total_amount "
                + "FROM purchase_requisitions r "
                + "WHERE " + scope.clause() + " AND r.status = 'SUBMITTED' "
                + "ORDER BY r.submitted_at ASC NULLS LAST, r.id ASC LIMIT ?";

        return jdbc.query(sql, (rs, rowNum) -> {
            Instant submitted = toInstant(rs.getObject("submitted_at"));
            long daysWaiting = submitted != null ? Math.max(0, Duration.between(submitted, now).toDays()) : 0;
            return new AgingApprovalException(
                    rs.getLong("id"),
                    rs.getString("pr_number"),
                    rs.getObject("branch_id") != null ? rs.getLong("branch_id") : null,
                    rs.getString("priority"),
                    submitted,
                    daysWaiting,
                    normalizeCurrency(rs.getString("currency")),
                    scaleMoney(rs.getBigDecimal("estimated_total_amount"))
            );
        }, params.toArray());
    }

    private List<SpendFlowBucket> buildSpendFlowSeries(
            LocalDate from,
            LocalDate to,
            AnalyticsGranularity granularity,
            String chartCurrency,
            DailyWindowData poData,
            DailyWindowData grnData,
            DailyWindowData invoiceData,
            DailyWindowData paymentData,
            DailyWindowData returnData
    ) {
        Map<String, MutableBucket> buckets = new LinkedHashMap<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            BucketMeta meta = resolveBucketMeta(d, granularity);
            buckets.computeIfAbsent(meta.key(), k -> new MutableBucket(meta.key(), meta.label(), meta.secondaryLabel()));
        }

        accumulateIntoBuckets(poData, from, to, granularity, chartCurrency, buckets,
                (b, amt) -> b.poCommitted = b.poCommitted.add(amt));
        accumulateIntoBuckets(grnData, from, to, granularity, chartCurrency, buckets,
                (b, amt) -> b.grnReceived = b.grnReceived.add(amt));
        accumulateIntoBuckets(invoiceData, from, to, granularity, chartCurrency, buckets,
                (b, amt) -> b.invoicedSpend = b.invoicedSpend.add(amt));
        accumulateIntoBuckets(paymentData, from, to, granularity, chartCurrency, buckets,
                (b, amt) -> b.paymentsDisbursed = b.paymentsDisbursed.add(amt));
        accumulateIntoBuckets(returnData, from, to, granularity, chartCurrency, buckets,
                (b, amt) -> b.returnsPosted = b.returnsPosted.add(amt));

        return buckets.values().stream()
                .map(b -> new SpendFlowBucket(
                        b.bucketKey,
                        b.label,
                        b.secondaryLabel,
                        scaleMoney(b.poCommitted),
                        scaleMoney(b.grnReceived),
                        scaleMoney(b.invoicedSpend),
                        scaleMoney(b.paymentsDisbursed),
                        scaleMoney(b.returnsPosted)
                ))
                .toList();
    }

    private void accumulateIntoBuckets(
            DailyWindowData data,
            LocalDate from,
            LocalDate to,
            AnalyticsGranularity granularity,
            String chartCurrency,
            Map<String, MutableBucket> buckets,
            BiConsumer<MutableBucket, BigDecimal> accumulator
    ) {
        for (DailyEntry entry : data.rows()) {
            if (entry.date() == null || entry.date().isBefore(from) || entry.date().isAfter(to)) {
                continue;
            }
            if (!chartCurrency.equalsIgnoreCase(entry.currency())) {
                continue;
            }
            BucketMeta meta = resolveBucketMeta(entry.date(), granularity);
            MutableBucket bucket = buckets.get(meta.key());
            if (bucket != null) {
                accumulator.accept(bucket, entry.amount());
            }
        }
    }

    private BucketMeta resolveBucketMeta(LocalDate adDate, AnalyticsGranularity granularity) {
        if (granularity == AnalyticsGranularity.WEEK) {
            LocalDate weekStart = adDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            String key = weekStart.toString();
            String label = WEEK_LABEL.format(weekStart);
            return new BucketMeta(key, label, weekStart.toString());
        }
        if (granularity == AnalyticsGranularity.BS_MONTH) {
            try {
                NepaliDate bs = NepaliDateConverter.fromAd(adDate);
                String key = String.format("%04d-%02d", bs.year(), bs.month());
                String label = BS_MONTH_NAMES[bs.month()] + " " + bs.year();
                String secondary = AD_MONTH_LABEL.format(adDate);
                return new BucketMeta(key, label, secondary);
            } catch (RuntimeException ex) {
                log.debug("Date {} outside BS range; falling back to AD month bucket", adDate);
            }
        }
        YearMonth ym = YearMonth.from(adDate);
        return new BucketMeta(ym.toString(), AD_MONTH_LABEL.format(adDate), ym.toString());
    }

    private List<LifecycleStage> buildLifecycleFunnel(
            AuthorizedSections sections,
            PrWindowSummary prSummary,
            TrendKpiMetric poKpi,
            TrendKpiMetric grnKpi,
            TrendKpiMetric invoicedKpi,
            TrendKpiMetric paymentKpi,
            CycleEfficiencyKpi cycleEfficiency
    ) {
        long prBase = prSummary.raisedCount() > 0 ? prSummary.raisedCount() : poKpi.currentCount();
        List<LifecycleStage> stages = new ArrayList<>();

        stages.add(new LifecycleStage(
                "REQUISITION_RAISED",
                "Requisitions Raised",
                sections.requisitions(),
                prSummary.raisedCount(),
                prSummary.raisedByCurrency(),
                sections.requisitions() && prSummary.raisedCount() > 0 ? 100.0 : null,
                null
        ));

        stages.add(new LifecycleStage(
                "REQUISITION_APPROVED",
                "PRs Approved",
                sections.requisitions(),
                prSummary.approvedCount(),
                prSummary.approvedByCurrency(),
                conversionPercent(prSummary.approvedCount(), prSummary.raisedCount()),
                cycleEfficiency.avgApprovalHours() != null
                        ? round1(cycleEfficiency.avgApprovalHours() / 24.0)
                        : null
        ));

        stages.add(new LifecycleStage(
                "PO_ISSUED",
                "Purchase Orders",
                sections.purchaseOrders(),
                poKpi.currentCount(),
                poKpi.currentByCurrency(),
                conversionPercent(poKpi.currentCount(), prBase),
                cycleEfficiency.avgPrToPoDays()
        ));

        long grnBase = poKpi.currentCount() > 0 ? poKpi.currentCount() : prBase;
        stages.add(new LifecycleStage(
                "GRN_POSTED",
                "Goods Received",
                sections.goodsReceipts(),
                grnKpi.currentCount(),
                grnKpi.currentByCurrency(),
                conversionPercent(grnKpi.currentCount(), grnBase),
                cycleEfficiency.avgPoToGrnDays()
        ));

        long invBase = grnKpi.currentCount() > 0 ? grnKpi.currentCount() : grnBase;
        stages.add(new LifecycleStage(
                "INVOICED",
                "Invoices Billed",
                sections.purchaseInvoices(),
                invoicedKpi.currentCount(),
                invoicedKpi.currentByCurrency(),
                conversionPercent(invoicedKpi.currentCount(), invBase),
                null
        ));

        long payBase = invoicedKpi.currentCount() > 0 ? invoicedKpi.currentCount() : invBase;
        stages.add(new LifecycleStage(
                "PAID",
                "Payments Disbursed",
                sections.supplierPayments(),
                paymentKpi.currentCount(),
                paymentKpi.currentByCurrency(),
                conversionPercent(paymentKpi.currentCount(), payBase),
                null
        ));

        return stages;
    }

    private TrendKpiMetric toTrendKpi(
            boolean authorized,
            DailyWindowData window,
            LocalDate currentFrom,
            String chartCurrency
    ) {
        if (!authorized) {
            return TrendKpiMetric.unauthorized();
        }
        long currentCount = 0;
        long previousCount = 0;
        Map<String, BigDecimal> currentTotals = new TreeMap<>();
        Map<String, BigDecimal> previousTotals = new TreeMap<>();

        for (DailyEntry entry : window.rows()) {
            if (entry.date() == null) continue;
            if (!entry.date().isBefore(currentFrom)) {
                currentCount += entry.count();
                currentTotals.merge(entry.currency(), entry.amount(), BigDecimal::add);
            } else {
                previousCount += entry.count();
                previousTotals.merge(entry.currency(), entry.amount(), BigDecimal::add);
            }
        }

        BigDecimal currChart = currentTotals.getOrDefault(chartCurrency, BigDecimal.ZERO);
        BigDecimal prevChart = previousTotals.getOrDefault(chartCurrency, BigDecimal.ZERO);
        Double deltaPercent = computeDeltaPercent(currChart, prevChart);

        return new TrendKpiMetric(
                true,
                currentCount,
                previousCount,
                toCurrencyList(currentTotals),
                toCurrencyList(previousTotals),
                deltaPercent
        );
    }

    private List<String> collectCurrencies(
            DailyWindowData poData,
            DailyWindowData grnData,
            DailyWindowData invoiceData,
            DailyWindowData paymentData,
            DailyWindowData returnData,
            OpenCommitmentKpi openCommitments,
            SnapshotPayableKpi payablesSnapshot
    ) {
        Set<String> set = new LinkedHashSet<>();
        addCurrencies(set, poData);
        addCurrencies(set, grnData);
        addCurrencies(set, invoiceData);
        addCurrencies(set, paymentData);
        addCurrencies(set, returnData);
        openCommitments.openCommitmentByCurrency().forEach(c -> set.add(c.currency()));
        payablesSnapshot.unpaidByCurrency().forEach(c -> set.add(c.currency()));
        payablesSnapshot.unallocatedAdvanceByCurrency().forEach(c -> set.add(c.currency()));

        List<String> list = new ArrayList<>(set);
        list.sort((a, b) -> {
            if (DEFAULT_CURRENCY.equals(a) && !DEFAULT_CURRENCY.equals(b)) return -1;
            if (!DEFAULT_CURRENCY.equals(a) && DEFAULT_CURRENCY.equals(b)) return 1;
            return a.compareTo(b);
        });
        if (list.isEmpty()) {
            list.add(DEFAULT_CURRENCY);
        }
        return list;
    }

    private void addCurrencies(Set<String> target, DailyWindowData data) {
        for (DailyEntry entry : data.rows()) {
            target.add(entry.currency());
        }
    }

    private String resolveChartCurrency(String requestedCurrency, List<String> available) {
        if (requestedCurrency != null && !requestedCurrency.isBlank()) {
            String normalized = requestedCurrency.trim().toUpperCase(Locale.ROOT);
            if (available.contains(normalized)) {
                return normalized;
            }
        }
        return available.isEmpty() ? DEFAULT_CURRENCY : available.get(0);
    }

    private List<CurrencyAmount> queryCurrencyTotals(String sql, Object[] params) {
        return jdbc.query(sql, (rs, rowNum) -> new CurrencyAmount(
                normalizeCurrency(rs.getString("currency")),
                scaleMoney(rs.getBigDecimal("amount"))
        ), params);
    }

    private static Double computeDeltaPercent(BigDecimal current, BigDecimal previous) {
        if (previous == null || previous.compareTo(BigDecimal.ZERO) == 0) {
            return null;
        }
        BigDecimal delta = current.subtract(previous)
                .multiply(BigDecimal.valueOf(100))
                .divide(previous, 1, RoundingMode.HALF_UP);
        return delta.doubleValue();
    }

    private static Double conversionPercent(long numerator, long denominator) {
        if (denominator <= 0) {
            return null;
        }
        return round1(Math.min(100.0, ((double) numerator * 100.0) / denominator));
    }

    private static Double averagePositiveHours(List<Map<String, Object>> rows, String startCol, String endCol) {
        long count = 0;
        double sumHours = 0;
        for (Map<String, Object> row : rows) {
            Instant start = toInstant(row.get(startCol));
            Instant end = toInstant(row.get(endCol));
            if (start != null && end != null && !end.isBefore(start)) {
                sumHours += Duration.between(start, end).toMinutes() / 60.0;
                count++;
            }
        }
        return count > 0 ? round1(sumHours / count) : null;
    }

    private static Double averageNonNegativeDays(List<Map<String, Object>> rows, String startCol, String endCol) {
        long count = 0;
        long sumDays = 0;
        for (Map<String, Object> row : rows) {
            LocalDate start = toLocalDate(row.get(startCol));
            LocalDate end = toLocalDate(row.get(endCol));
            if (start != null && end != null && !end.isBefore(start)) {
                sumDays += ChronoUnit.DAYS.between(start, end);
                count++;
            }
        }
        return count > 0 ? round1((double) sumDays / count) : null;
    }

    private static List<CurrencyAmount> toCurrencyList(Map<String, BigDecimal> map) {
        return map.entrySet().stream()
                .map(e -> new CurrencyAmount(e.getKey(), scaleMoney(e.getValue())))
                .toList();
    }

    private static Instant toInstant(Object val) {
        if (val == null) return null;
        if (val instanceof Instant inst) return inst;
        if (val instanceof Timestamp ts) return ts.toInstant();
        return Instant.parse(val.toString());
    }

    private record DailyEntry(LocalDate date, String currency, long count, BigDecimal amount) {}

    private record DailyWindowData(List<DailyEntry> rows) {
        static DailyWindowData empty() {
            return new DailyWindowData(List.of());
        }
    }

    private record PrWindowSummary(
            long raisedCount,
            long approvedCount,
            List<CurrencyAmount> raisedByCurrency,
            List<CurrencyAmount> approvedByCurrency
    ) {
        static PrWindowSummary empty() {
            return new PrWindowSummary(0, 0, List.of(), List.of());
        }
    }

    private record BucketMeta(String key, String label, String secondaryLabel) {}

    private static final class MutableBucket {
        final String bucketKey;
        final String label;
        final String secondaryLabel;
        BigDecimal poCommitted = BigDecimal.ZERO;
        BigDecimal grnReceived = BigDecimal.ZERO;
        BigDecimal invoicedSpend = BigDecimal.ZERO;
        BigDecimal paymentsDisbursed = BigDecimal.ZERO;
        BigDecimal returnsPosted = BigDecimal.ZERO;

        MutableBucket(String bucketKey, String label, String secondaryLabel) {
            this.bucketKey = bucketKey;
            this.label = label;
            this.secondaryLabel = secondaryLabel;
        }
    }
}
