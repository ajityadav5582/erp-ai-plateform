package com.erp.business.procurement.analytics;

import com.erp.business.procurement.analytics.ProcurementAnalyticsSupport.ScopeFilter;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.AuthorizedSections;
import com.erp.business.procurement.analytics.dto.ProcurementIntelligenceDto.BranchBurnRateRow;
import com.erp.business.procurement.analytics.dto.ProcurementIntelligenceDto.ForecastSummary;
import com.erp.business.procurement.analytics.dto.ProcurementIntelligenceDto.LeadTimeDriftAlert;
import com.erp.business.procurement.analytics.dto.ProcurementIntelligenceDto.PriceCreepAlert;
import com.erp.business.procurement.analytics.dto.ProcurementIntelligenceDto.ProcurementInsightAlert;
import com.erp.business.procurement.analytics.dto.ProcurementIntelligenceDto.ProcurementIntelligenceResponse;
import com.erp.business.procurement.shared.security.ProcurementPermissions;
import com.erp.business.procurement.shared.security.PurchaseOrderPermissions;
import com.erp.business.procurement.shared.security.PurchaseRequisitionPermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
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
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.erp.business.procurement.analytics.ProcurementAnalyticsSupport.*;

/**
 * Phase 3 procurement intelligence service: spend run-rate forecasting, branch demand-to-bill
 * burn rates, unit price-creep detection, supplier lead-time drift, and spend anomaly alerts.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProcurementIntelligenceServiceImpl implements ProcurementIntelligenceService {

    private static final int MAX_LIMIT = 20;
    private static final double MIN_PRICE_CREEP_PERCENT = 5.0;
    private static final double HIGH_PRICE_CREEP_PERCENT = 15.0;
    private static final double MIN_LEAD_DRIFT_DAYS = 1.5;
    private static final double OTD_WARNING_PERCENT = 80.0;
    private static final double DIRECT_SPEND_WARNING_PERCENT = 35.0;
    private static final double SUPPLIER_CONCENTRATION_WARNING_PERCENT = 50.0;
    private static final BigDecimal SPIKE_MULTIPLE = new BigDecimal("2.5");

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
    public ProcurementIntelligenceResponse getIntelligence(
            Long tenantId,
            Long companyId,
            LocalDate from,
            LocalDate to,
            Long requestedBranchId,
            boolean companyWide,
            String currency,
            int limit
    ) {
        requireTenantCompany(tenantId, companyId);

        LocalDate today = LocalDate.now();
        LocalDate resolvedTo = to != null ? to : today;
        LocalDate resolvedFrom = from != null ? from : resolvedTo.minusMonths(5).withDayOfMonth(1);
        validateDateWindow(resolvedFrom, resolvedTo);

        long windowDays = Math.max(1L, ChronoUnit.DAYS.between(resolvedFrom, resolvedTo) + 1);
        LocalDate previousTo = resolvedFrom.minusDays(1);
        LocalDate previousFrom = previousTo.minusDays(windowDays - 1);

        int boundedLimit = Math.max(1, Math.min(limit, MAX_LIMIT));
        Long branchId = resolveBranchFilter(branchScopeGuard, requestedBranchId, companyWide);
        boolean isCompanyWide = branchId == null;
        AuthorizedSections sections = resolveAuthorizedSections(context);

        List<String> availableCurrencies = discoverCurrencies(
                tenantId, companyId, branchId, previousFrom, resolvedTo, sections);
        String chartCurrency = resolveChartCurrency(currency, availableCurrencies);

        ForecastSummary forecast = sections.purchaseInvoices()
                ? loadForecastSummary(tenantId, companyId, branchId, previousFrom, resolvedFrom, resolvedTo, windowDays, chartCurrency, sections)
                : ForecastSummary.unauthorized(windowDays);

        List<BranchBurnRateRow> branchBurnRates = (sections.requisitions() || sections.purchaseOrders() || sections.purchaseInvoices())
                ? loadBranchBurnRates(tenantId, companyId, branchId, resolvedFrom, resolvedTo, windowDays, chartCurrency, sections)
                : List.of();

        List<PriceCreepAlert> priceCreepAlerts = sections.purchaseInvoices()
                ? loadPriceCreepAlerts(tenantId, companyId, branchId, previousFrom, resolvedFrom, resolvedTo, chartCurrency, boundedLimit)
                : List.of();

        List<LeadTimeDriftAlert> leadTimeDriftAlerts = (sections.goodsReceipts() && sections.purchaseOrders())
                ? loadLeadTimeDriftAlerts(tenantId, companyId, branchId, previousFrom, resolvedFrom, resolvedTo, chartCurrency, boundedLimit)
                : List.of();

        List<ProcurementInsightAlert> insightAlerts = sections.purchaseInvoices()
                ? loadInsightAlerts(tenantId, companyId, branchId, resolvedFrom, resolvedTo, chartCurrency, boundedLimit)
                : List.of();

        return new ProcurementIntelligenceResponse(
                resolvedFrom,
                resolvedTo,
                previousFrom,
                previousTo,
                branchId,
                isCompanyWide,
                chartCurrency,
                availableCurrencies,
                sections,
                forecast,
                branchBurnRates,
                priceCreepAlerts,
                leadTimeDriftAlerts,
                insightAlerts
        );
    }

    private List<String> discoverCurrencies(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate from,
            LocalDate to,
            AuthorizedSections sections
    ) {
        Set<String> set = new LinkedHashSet<>();
        if (sections.purchaseInvoices()) {
            ScopeFilter s = scopeWhere("pi", tenantId, companyId, branchId);
            List<Object> params = new ArrayList<>(s.params());
            params.add(Date.valueOf(from));
            params.add(Date.valueOf(to));
            set.addAll(jdbc.queryForList(
                    "SELECT DISTINCT pi.currency FROM purchase_invoices pi WHERE " + s.clause()
                            + " AND pi.status <> 'CANCELLED' AND pi.invoice_date BETWEEN ? AND ?",
                    String.class,
                    params.toArray()));
        }
        if (sections.purchaseOrders()) {
            ScopeFilter s = scopeWhere("o", tenantId, companyId, branchId);
            List<Object> params = new ArrayList<>(s.params());
            params.add(Date.valueOf(from));
            params.add(Date.valueOf(to));
            set.addAll(jdbc.queryForList(
                    "SELECT DISTINCT o.currency FROM purchase_orders o WHERE " + s.clause()
                            + " AND o.status IN ('APPROVED','PARTIALLY_RECEIVED','RECEIVED','CLOSED') "
                            + "AND o.order_date BETWEEN ? AND ?",
                    String.class,
                    params.toArray()));
        }

        List<String> list = new ArrayList<>();
        for (String raw : set) {
            String normalized = normalizeCurrency(raw);
            if (!list.contains(normalized)) {
                list.add(normalized);
            }
        }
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

    private static String resolveChartCurrency(String requested, List<String> available) {
        if (requested != null && !requested.isBlank()) {
            String norm = requested.trim().toUpperCase(Locale.ROOT);
            if (available.contains(norm)) {
                return norm;
            }
        }
        return available.isEmpty() ? DEFAULT_CURRENCY : available.get(0);
    }

    private ForecastSummary loadForecastSummary(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate previousFrom,
            LocalDate from,
            LocalDate to,
            long windowDays,
            String chartCurrency,
            AuthorizedSections sections
    ) {
        ScopeFilter s = scopeWhere("pi", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>();
        params.add(Date.valueOf(from));
        params.add(Date.valueOf(from));
        params.addAll(s.params());
        params.add(chartCurrency);
        params.add(Date.valueOf(previousFrom));
        params.add(Date.valueOf(to));

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT "
                        + "COALESCE(SUM(CASE WHEN pi.invoice_date >= ? THEN pi.total_amount ELSE 0 END), 0) AS current_spend, "
                        + "COALESCE(SUM(CASE WHEN pi.invoice_date < ? THEN pi.total_amount ELSE 0 END), 0) AS prev_spend "
                        + "FROM purchase_invoices pi WHERE " + s.clause()
                        + " AND pi.status <> 'CANCELLED' AND pi.currency = ? "
                        + "AND pi.invoice_date BETWEEN ? AND ?",
                params.toArray());

        BigDecimal currentSpend = toMoney(row.get("current_spend"));
        BigDecimal prevSpend = toMoney(row.get("prev_spend"));

        BigDecimal days = BigDecimal.valueOf(windowDays);
        BigDecimal currentDaily = currentSpend.divide(days, MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal prevDaily = prevSpend.divide(days, MONEY_SCALE, RoundingMode.HALF_UP);
        Double runRateDelta = prevDaily.compareTo(BigDecimal.ZERO) > 0
                ? currentDaily.subtract(prevDaily)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(prevDaily, 1, RoundingMode.HALF_UP)
                        .doubleValue()
                : null;

        BigDecimal projected30 = scaleMoney(currentDaily.multiply(BigDecimal.valueOf(30)));
        BigDecimal projected90 = scaleMoney(currentDaily.multiply(BigDecimal.valueOf(90)));

        // Near-term cash commitment = open PO commitment + unpaid AP balance in chartCurrency
        List<Object> apParams = new ArrayList<>(s.params());
        apParams.add(chartCurrency);
        Map<String, Object> apRow = jdbc.queryForMap(
                "SELECT COALESCE(SUM(pi.balance_amount), 0) AS unpaid_ap "
                        + "FROM purchase_invoices pi WHERE " + s.clause()
                        + " AND pi.status IN ('APPROVED', 'PARTIALLY_PAID') "
                        + "AND pi.balance_amount > 0 AND pi.currency = ?",
                apParams.toArray());
        BigDecimal cashNeed = toMoney(apRow.get("unpaid_ap"));

        if (sections.purchaseOrders()) {
            ScopeFilter os = scopeWhere("o", tenantId, companyId, branchId);
            List<Object> poParams = new ArrayList<>(os.params());
            poParams.add(chartCurrency);
            Map<String, Object> poRow = jdbc.queryForMap(
                    "SELECT COALESCE(SUM(o.total_amount - o.received_amount), 0) AS open_po "
                            + "FROM purchase_orders o WHERE " + os.clause()
                            + " AND o.status IN ('APPROVED', 'PARTIALLY_RECEIVED') "
                            + "AND (o.total_amount - o.received_amount) > 0 AND o.currency = ?",
                    poParams.toArray());
            cashNeed = scaleMoney(cashNeed.add(toMoney(poRow.get("open_po"))));
        }

        return new ForecastSummary(
                true, windowDays, currentSpend, prevSpend, currentDaily, prevDaily,
                runRateDelta, projected30, projected90, cashNeed);
    }

    private List<BranchBurnRateRow> loadBranchBurnRates(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate from,
            LocalDate to,
            long windowDays,
            String chartCurrency,
            AuthorizedSections sections
    ) {
        Map<Long, BranchAcc> branches = new LinkedHashMap<>();

        if (sections.requisitions()) {
            ScopeFilter s = scopeWhere("r", tenantId, companyId, branchId);
            List<Object> params = new ArrayList<>(s.params());
            params.add(chartCurrency);
            params.add(Date.valueOf(from));
            params.add(Date.valueOf(to));
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT r.branch_id, COALESCE(SUM(r.approved_total_amount), 0) AS approved_amt "
                            + "FROM purchase_requisitions r WHERE " + s.clause()
                            + " AND r.status IN ('APPROVED', 'CONVERTED_TO_PO') "
                            + "AND r.currency = ? AND r.request_date BETWEEN ? AND ? "
                            + "GROUP BY r.branch_id",
                    params.toArray());
            for (Map<String, Object> r : rows) {
                Long bid = r.get("branch_id") != null ? toLong(r.get("branch_id")) : null;
                branches.computeIfAbsent(bid, BranchAcc::new).approved = toMoney(r.get("approved_amt"));
            }
        }

        if (sections.purchaseOrders()) {
            ScopeFilter s = scopeWhere("o", tenantId, companyId, branchId);
            List<Object> params = new ArrayList<>(s.params());
            params.add(chartCurrency);
            params.add(Date.valueOf(from));
            params.add(Date.valueOf(to));
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT o.branch_id, COALESCE(SUM(o.total_amount), 0) AS ordered_amt "
                            + "FROM purchase_orders o WHERE " + s.clause()
                            + " AND o.status IN ('APPROVED','PARTIALLY_RECEIVED','RECEIVED','CLOSED') "
                            + "AND o.currency = ? AND o.order_date BETWEEN ? AND ? "
                            + "GROUP BY o.branch_id",
                    params.toArray());
            for (Map<String, Object> r : rows) {
                Long bid = r.get("branch_id") != null ? toLong(r.get("branch_id")) : null;
                branches.computeIfAbsent(bid, BranchAcc::new).ordered = toMoney(r.get("ordered_amt"));
            }
        }

        if (sections.purchaseInvoices()) {
            ScopeFilter s = scopeWhere("pi", tenantId, companyId, branchId);
            List<Object> params = new ArrayList<>(s.params());
            params.add(chartCurrency);
            params.add(Date.valueOf(from));
            params.add(Date.valueOf(to));
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT pi.branch_id, COALESCE(SUM(pi.total_amount), 0) AS billed_amt "
                            + "FROM purchase_invoices pi WHERE " + s.clause()
                            + " AND pi.status <> 'CANCELLED' AND pi.currency = ? "
                            + "AND pi.invoice_date BETWEEN ? AND ? "
                            + "GROUP BY pi.branch_id",
                    params.toArray());
            for (Map<String, Object> r : rows) {
                Long bid = r.get("branch_id") != null ? toLong(r.get("branch_id")) : null;
                branches.computeIfAbsent(bid, BranchAcc::new).billed = toMoney(r.get("billed_amt"));
            }
        }

        BigDecimal days = BigDecimal.valueOf(windowDays);
        return branches.values().stream()
                .map(b -> {
                    BigDecimal daily = b.billed.divide(days, MONEY_SCALE, RoundingMode.HALF_UP);
                    BigDecimal proj30 = scaleMoney(daily.multiply(BigDecimal.valueOf(30)));
                    Double util = b.approved.compareTo(BigDecimal.ZERO) > 0
                            ? sharePercent(b.billed, b.approved)
                            : null;
                    return new BranchBurnRateRow(
                            b.branchId,
                            scaleMoney(b.approved),
                            scaleMoney(b.ordered),
                            scaleMoney(b.billed),
                            daily,
                            proj30,
                            util
                    );
                })
                .sorted(Comparator.comparing(BranchBurnRateRow::billedSpendAmount, Comparator.reverseOrder()))
                .toList();
    }

    private List<PriceCreepAlert> loadPriceCreepAlerts(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate previousFrom,
            LocalDate from,
            LocalDate to,
            String chartCurrency,
            int limit
    ) {
        ScopeFilter s = scopeWhere("pi", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(chartCurrency);
        params.add(Date.valueOf(previousFrom));
        params.add(Date.valueOf(to));

        String sql = "SELECT pil.item_id, pil.item_code, pil.item_name, pil.uom_code, "
                + "pi.invoice_date, pi.supplier_name, pil.quantity, pil.line_amount "
                + "FROM purchase_invoice_lines pil "
                + "JOIN purchase_invoices pi ON pi.id = pil.purchase_invoice_id "
                + "AND pi.tenant_id = pil.tenant_id AND pi.company_id = pil.company_id "
                + "WHERE " + s.clause()
                + " AND pi.status <> 'CANCELLED' AND pi.currency = ? "
                + "AND pi.invoice_date BETWEEN ? AND ? "
                + "ORDER BY pi.invoice_date ASC, pi.id ASC";

        Map<Long, ItemPriceAcc> items = new HashMap<>();
        List<Map<String, Object>> rows = jdbc.queryForList(sql, params.toArray());
        for (Map<String, Object> r : rows) {
            LocalDate date = toLocalDate(r.get("invoice_date"));
            BigDecimal qty = toQty(r.get("quantity"));
            BigDecimal amt = toMoney(r.get("line_amount"));
            if (date == null || qty.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            Long itemId = toLong(r.get("item_id"));
            ItemPriceAcc acc = items.computeIfAbsent(itemId, id -> new ItemPriceAcc(
                    id, str(r.get("item_code")), str(r.get("item_name")), str(r.get("uom_code"))));
            acc.latestSupplier = str(r.get("supplier_name"));
            if (date.isBefore(from)) {
                acc.prevQty = acc.prevQty.add(qty);
                acc.prevSpend = acc.prevSpend.add(amt);
            } else {
                acc.currQty = acc.currQty.add(qty);
                acc.currSpend = acc.currSpend.add(amt);
            }
        }

        List<PriceCreepAlert> alerts = new ArrayList<>();
        for (ItemPriceAcc acc : items.values()) {
            if (acc.prevQty.compareTo(BigDecimal.ZERO) <= 0 || acc.currQty.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal prevAvg = acc.prevSpend.divide(acc.prevQty, MONEY_SCALE, RoundingMode.HALF_UP);
            BigDecimal currAvg = acc.currSpend.divide(acc.currQty, MONEY_SCALE, RoundingMode.HALF_UP);
            if (prevAvg.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal diff = currAvg.subtract(prevAvg);
            double changePct = diff.multiply(BigDecimal.valueOf(100))
                    .divide(prevAvg, 1, RoundingMode.HALF_UP)
                    .doubleValue();
            if (changePct < MIN_PRICE_CREEP_PERCENT) {
                continue;
            }
            BigDecimal impact = scaleMoney(diff.multiply(acc.currQty));
            String severity = changePct >= HIGH_PRICE_CREEP_PERCENT ? "HIGH" : "MEDIUM";
            alerts.add(new PriceCreepAlert(
                    acc.itemId, acc.itemCode, acc.itemName, acc.uomCode,
                    prevAvg, currAvg, changePct, acc.currQty, impact, acc.latestSupplier, severity
            ));
        }

        alerts.sort(Comparator.comparing(PriceCreepAlert::estimatedCostImpact, Comparator.reverseOrder()));
        return alerts.size() > limit ? alerts.subList(0, limit) : alerts;
    }

    private List<LeadTimeDriftAlert> loadLeadTimeDriftAlerts(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate previousFrom,
            LocalDate from,
            LocalDate to,
            String chartCurrency,
            int limit
    ) {
        ScopeFilter s = scopeWhere("gr", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(chartCurrency);
        params.add(Date.valueOf(previousFrom));
        params.add(Date.valueOf(to));

        String sql = "SELECT gr.supplier_id, gr.supplier_name, o.order_date, "
                + "o.expected_delivery_date, gr.receipt_date "
                + "FROM goods_receipts gr "
                + "JOIN purchase_orders o ON o.id = gr.purchase_order_id "
                + "AND o.tenant_id = gr.tenant_id AND o.company_id = gr.company_id "
                + "WHERE " + s.clause()
                + " AND gr.status = 'POSTED' AND gr.currency = ? "
                + "AND gr.receipt_date BETWEEN ? AND ?";

        Map<Long, SupplierLeadAcc> map = new HashMap<>();
        List<Map<String, Object>> rows = jdbc.queryForList(sql, params.toArray());
        for (Map<String, Object> r : rows) {
            LocalDate orderDate = toLocalDate(r.get("order_date"));
            LocalDate receiptDate = toLocalDate(r.get("receipt_date"));
            LocalDate expectedDate = toLocalDate(r.get("expected_delivery_date"));
            if (orderDate == null || receiptDate == null || receiptDate.isBefore(orderDate)) {
                continue;
            }
            long leadDays = ChronoUnit.DAYS.between(orderDate, receiptDate);
            Long supplierId = toLong(r.get("supplier_id"));
            SupplierLeadAcc acc = map.computeIfAbsent(supplierId,
                    id -> new SupplierLeadAcc(id, str(r.get("supplier_name"))));
            if (receiptDate.isBefore(from)) {
                acc.prevCount++;
                acc.prevLeadSum += leadDays;
            } else {
                acc.currCount++;
                acc.currLeadSum += leadDays;
                if (expectedDate != null) {
                    acc.currWithExpected++;
                    if (!receiptDate.isAfter(expectedDate)) {
                        acc.currOnTime++;
                    }
                }
            }
        }

        List<LeadTimeDriftAlert> alerts = new ArrayList<>();
        for (SupplierLeadAcc acc : map.values()) {
            if (acc.currCount == 0) continue;
            double currAvg = round1((double) acc.currLeadSum / acc.currCount);
            Double prevAvg = acc.prevCount > 0 ? round1((double) acc.prevLeadSum / acc.prevCount) : null;
            Double drift = prevAvg != null ? round1(currAvg - prevAvg) : null;
            Double otd = acc.currWithExpected > 0
                    ? round1(((double) acc.currOnTime * 100.0) / acc.currWithExpected)
                    : null;

            boolean drifting = drift != null && drift >= MIN_LEAD_DRIFT_DAYS;
            boolean lowOtd = otd != null && otd < OTD_WARNING_PERCENT;
            if (!drifting && !lowOtd) continue;

            String severity = (otd != null && otd < 60.0) || (drift != null && drift >= 5.0) ? "HIGH" : "MEDIUM";
            alerts.add(new LeadTimeDriftAlert(
                    acc.supplierId, acc.supplierName, acc.currCount, prevAvg, currAvg, drift, otd, severity));
        }

        alerts.sort(Comparator.comparing(
                (LeadTimeDriftAlert a) -> a.driftDays() != null ? a.driftDays() : 0.0,
                Comparator.reverseOrder()));
        return alerts.size() > limit ? alerts.subList(0, limit) : alerts;
    }

    private List<ProcurementInsightAlert> loadInsightAlerts(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate from,
            LocalDate to,
            String chartCurrency,
            int limit
    ) {
        ScopeFilter s = scopeWhere("pi", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(chartCurrency);
        params.add(Date.valueOf(from));
        params.add(Date.valueOf(to));

        List<Map<String, Object>> invoices = jdbc.queryForList(
                "SELECT pi.id, pi.invoice_number, pi.invoice_date, pi.invoice_type, "
                        + "pi.supplier_id, pi.supplier_name, pi.total_amount "
                        + "FROM purchase_invoices pi "
                        + "WHERE " + s.clause()
                        + " AND pi.status <> 'CANCELLED' AND pi.currency = ? "
                        + "AND pi.invoice_date BETWEEN ? AND ? "
                        + "ORDER BY pi.total_amount DESC",
                params.toArray());

        if (invoices.isEmpty()) {
            return List.of();
        }

        BigDecimal totalSpend = BigDecimal.ZERO;
        BigDecimal directSpend = BigDecimal.ZERO;
        long directCount = 0;
        Map<Long, BigDecimal> spendBySupplier = new HashMap<>();
        Map<Long, String> supplierNames = new HashMap<>();

        for (Map<String, Object> inv : invoices) {
            BigDecimal amt = toMoney(inv.get("total_amount"));
            totalSpend = totalSpend.add(amt);
            if ("DIRECT".equals(str(inv.get("invoice_type")))) {
                directSpend = directSpend.add(amt);
                directCount++;
            }
            Long sid = toLong(inv.get("supplier_id"));
            spendBySupplier.merge(sid, amt, BigDecimal::add);
            supplierNames.putIfAbsent(sid, str(inv.get("supplier_name")));
        }

        List<ProcurementInsightAlert> alerts = new ArrayList<>();

        // 1. Direct (non-PO) spend concentration signal
        if (totalSpend.compareTo(BigDecimal.ZERO) > 0 && directCount >= 2) {
            Double directPct = sharePercent(directSpend, totalSpend);
            if (directPct >= DIRECT_SPEND_WARNING_PERCENT) {
                alerts.add(new ProcurementInsightAlert(
                        "DIRECT_SPEND_HIGH",
                        directPct >= 60.0 ? "HIGH" : "MEDIUM",
                        "High Un-Ordered Direct Spend (" + directPct + "%)",
                        directCount + " direct invoices bypass PO/GRN controls in " + chartCurrency + ".",
                        null, null, to, scaleMoney(directSpend)
                ));
            }
        }

        // 2. Single-supplier spend concentration risk
        if (totalSpend.compareTo(BigDecimal.ZERO) > 0 && spendBySupplier.size() >= 2) {
            Map.Entry<Long, BigDecimal> topSup = spendBySupplier.entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .orElse(null);
            if (topSup != null) {
                Double sharePct = sharePercent(topSup.getValue(), totalSpend);
                if (sharePct >= SUPPLIER_CONCENTRATION_WARNING_PERCENT) {
                    alerts.add(new ProcurementInsightAlert(
                            "SUPPLIER_CONCENTRATION",
                            sharePct >= 70.0 ? "HIGH" : "MEDIUM",
                            "Supplier Concentration Risk (" + sharePct + "%)",
                            supplierNames.get(topSup.getKey()) + " represents " + sharePct
                                    + "% of billed spend in this window.",
                            topSup.getKey(), null, to, scaleMoney(topSup.getValue())
                    ));
                }
            }
        }

        // 3. Statistical high-value invoice spike (>= 2.5x window average when >= 5 bills)
        if (invoices.size() >= 5 && totalSpend.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal mean = totalSpend.divide(BigDecimal.valueOf(invoices.size()), MONEY_SCALE, RoundingMode.HALF_UP);
            BigDecimal spikeThreshold = mean.multiply(SPIKE_MULTIPLE);
            for (Map<String, Object> inv : invoices) {
                BigDecimal amt = toMoney(inv.get("total_amount"));
                if (amt.compareTo(spikeThreshold) >= 0) {
                    BigDecimal multiple = amt.divide(mean, 1, RoundingMode.HALF_UP);
                    alerts.add(new ProcurementInsightAlert(
                            "SPEND_SPIKE",
                            multiple.compareTo(BigDecimal.valueOf(4)) >= 0 ? "HIGH" : "MEDIUM",
                            "Spend Spike (" + multiple + "x Period Avg)",
                            str(inv.get("supplier_name")) + " bill exceeds typical invoice size.",
                            toLong(inv.get("id")),
                            str(inv.get("invoice_number")),
                            toLocalDate(inv.get("invoice_date")),
                            amt
                    ));
                }
                if (alerts.size() >= limit) break;
            }
        }

        return alerts.size() > limit ? alerts.subList(0, limit) : alerts;
    }

    private static final class BranchAcc {
        final Long branchId;
        BigDecimal approved = scaleMoney(BigDecimal.ZERO);
        BigDecimal ordered = scaleMoney(BigDecimal.ZERO);
        BigDecimal billed = scaleMoney(BigDecimal.ZERO);

        BranchAcc(Long branchId) {
            this.branchId = branchId;
        }
    }

    private static final class ItemPriceAcc {
        final Long itemId;
        final String itemCode;
        final String itemName;
        final String uomCode;
        String latestSupplier = "";
        BigDecimal prevQty = BigDecimal.ZERO;
        BigDecimal prevSpend = BigDecimal.ZERO;
        BigDecimal currQty = BigDecimal.ZERO;
        BigDecimal currSpend = BigDecimal.ZERO;

        ItemPriceAcc(Long itemId, String itemCode, String itemName, String uomCode) {
            this.itemId = itemId;
            this.itemCode = itemCode;
            this.itemName = itemName;
            this.uomCode = uomCode;
        }
    }

    private static final class SupplierLeadAcc {
        final Long supplierId;
        final String supplierName;
        long prevCount;
        long prevLeadSum;
        long currCount;
        long currLeadSum;
        long currWithExpected;
        long currOnTime;

        SupplierLeadAcc(Long supplierId, String supplierName) {
            this.supplierId = supplierId;
            this.supplierName = supplierName;
        }
    }
}
