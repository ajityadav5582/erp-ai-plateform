package com.erp.business.procurement.analytics;

import com.erp.business.procurement.analytics.ProcurementAnalyticsSupport.ScopeFilter;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.AuthorizedSections;
import com.erp.business.procurement.analytics.dto.ProcurementBreakdownDto.ApAgingBucket;
import com.erp.business.procurement.analytics.dto.ProcurementBreakdownDto.ItemSpendRow;
import com.erp.business.procurement.analytics.dto.ProcurementBreakdownDto.LandedCostChargeRow;
import com.erp.business.procurement.analytics.dto.ProcurementBreakdownDto.LandedCostSummary;
import com.erp.business.procurement.analytics.dto.ProcurementBreakdownDto.PaymentMethodRow;
import com.erp.business.procurement.analytics.dto.ProcurementBreakdownDto.ProcurementBreakdownsResponse;
import com.erp.business.procurement.analytics.dto.ProcurementBreakdownDto.SupplierScorecardRow;
import com.erp.business.procurement.analytics.dto.ProcurementBreakdownDto.TaxAndSettlementSummary;
import com.erp.business.procurement.analytics.dto.ProcurementBreakdownDto.TaxCategoryRow;
import com.erp.business.procurement.analytics.dto.ProcurementBreakdownDto.ThreeWayVarianceRow;
import com.erp.business.procurement.analytics.dto.ProcurementBreakdownDto.WarehouseSpendRow;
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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.erp.business.procurement.analytics.ProcurementAnalyticsSupport.*;

/**
 * Phase 2 analytical breakdown service: Supplier Scorecard, Top Items & Warehouses,
 * Landed Cost uplift, AP Aging, Tax/TDS & Payment mix, and 3-Way Variance monitoring.
 *
 * <p>Uses independent indexed SQL aggregates merged in memory by entity key so there
 * is never a cross-document Cartesian multiplication bug and zero N+1 round trips.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProcurementBreakdownServiceImpl implements ProcurementBreakdownService {

    private static final int MAX_LIMIT = 25;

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
    public ProcurementBreakdownsResponse getBreakdowns(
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

        int boundedLimit = Math.max(1, Math.min(limit, MAX_LIMIT));
        Long branchId = resolveBranchFilter(branchScopeGuard, requestedBranchId, companyWide);
        boolean isCompanyWide = branchId == null;
        AuthorizedSections sections = resolveAuthorizedSections(context);

        List<String> availableCurrencies = discoverCurrencies(
                tenantId, companyId, branchId, resolvedFrom, resolvedTo, sections);
        String chartCurrency = resolveChartCurrency(currency, availableCurrencies);

        SupplierScorecardResult scorecard = loadSupplierScorecard(
                tenantId, companyId, branchId, resolvedFrom, resolvedTo, chartCurrency, boundedLimit, sections);

        List<ItemSpendRow> topItems = sections.purchaseInvoices()
                ? loadTopItems(tenantId, companyId, branchId, resolvedFrom, resolvedTo, chartCurrency, boundedLimit)
                : List.of();

        List<WarehouseSpendRow> warehouses = sections.goodsReceipts()
                ? loadWarehouseSpend(tenantId, companyId, branchId, resolvedFrom, resolvedTo, chartCurrency)
                : List.of();

        LandedCostSummary landedCost = sections.goodsReceipts()
                ? loadLandedCostSummary(tenantId, companyId, branchId, resolvedFrom, resolvedTo, chartCurrency)
                : LandedCostSummary.unauthorized();

        List<ApAgingBucket> apAging = sections.purchaseInvoices()
                ? loadApAgingBuckets(tenantId, companyId, branchId, today, chartCurrency)
                : List.of();

        TaxAndSettlementSummary taxAndSettlement = (sections.purchaseInvoices() || sections.supplierPayments())
                ? loadTaxAndSettlementSummary(tenantId, companyId, branchId, resolvedFrom, resolvedTo, chartCurrency, sections)
                : TaxAndSettlementSummary.unauthorized();

        List<ThreeWayVarianceRow> threeWayVariances = (sections.purchaseInvoices() && sections.goodsReceipts() && sections.purchaseOrders())
                ? loadThreeWayVariances(tenantId, companyId, branchId, resolvedFrom, resolvedTo, chartCurrency, boundedLimit)
                : List.of();

        return new ProcurementBreakdownsResponse(
                resolvedFrom,
                resolvedTo,
                branchId,
                isCompanyWide,
                chartCurrency,
                availableCurrencies,
                sections,
                scorecard.totalBilledSpend(),
                scorecard.rows(),
                topItems,
                warehouses,
                landedCost,
                apAging,
                taxAndSettlement,
                threeWayVariances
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
        if (sections.goodsReceipts()) {
            ScopeFilter s = scopeWhere("gr", tenantId, companyId, branchId);
            List<Object> params = new ArrayList<>(s.params());
            params.add(Date.valueOf(from));
            params.add(Date.valueOf(to));
            set.addAll(jdbc.queryForList(
                    "SELECT DISTINCT gr.currency FROM goods_receipts gr WHERE " + s.clause()
                            + " AND gr.status = 'POSTED' AND gr.receipt_date BETWEEN ? AND ?",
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

    private static String resolveChartCurrency(String requestedCurrency, List<String> available) {
        if (requestedCurrency != null && !requestedCurrency.isBlank()) {
            String normalized = requestedCurrency.trim().toUpperCase(Locale.ROOT);
            if (available.contains(normalized)) {
                return normalized;
            }
        }
        return available.isEmpty() ? DEFAULT_CURRENCY : available.get(0);
    }

    private SupplierScorecardResult loadSupplierScorecard(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate from,
            LocalDate to,
            String chartCurrency,
            int limit,
            AuthorizedSections sections
    ) {
        Map<Long, SupplierAccumulator> map = new LinkedHashMap<>();
        BigDecimal totalBilledSpend = scaleMoney(BigDecimal.ZERO);

        if (sections.purchaseInvoices()) {
            ScopeFilter s = scopeWhere("pi", tenantId, companyId, branchId);
            List<Object> invParams = new ArrayList<>(s.params());
            invParams.add(chartCurrency);
            invParams.add(Date.valueOf(from));
            invParams.add(Date.valueOf(to));

            List<Map<String, Object>> invRows = jdbc.queryForList(
                    "SELECT pi.supplier_id, MAX(pi.supplier_code) AS supplier_code, "
                            + "MAX(pi.supplier_name) AS supplier_name, "
                            + "MAX(pi.supplier_vat_registration_status) AS vat_status, "
                            + "MAX(pi.supplier_tax_id) AS pan_number, "
                            + "COUNT(*) AS invoice_count, "
                            + "COALESCE(SUM(pi.total_amount), 0) AS billed_spend "
                            + "FROM purchase_invoices pi "
                            + "WHERE " + s.clause()
                            + " AND pi.status <> 'CANCELLED' AND pi.currency = ? "
                            + "AND pi.invoice_date BETWEEN ? AND ? "
                            + "GROUP BY pi.supplier_id",
                    invParams.toArray());

            for (Map<String, Object> r : invRows) {
                Long sid = toLong(r.get("supplier_id"));
                SupplierAccumulator acc = map.computeIfAbsent(sid,
                        id -> new SupplierAccumulator(id, str(r.get("supplier_code")), str(r.get("supplier_name"))));
                acc.applyVatSnapshot(str(r.get("vat_status")), str(r.get("pan_number")));
                acc.invoiceCount += toLong(r.get("invoice_count"));
                BigDecimal spend = toMoney(r.get("billed_spend"));
                acc.billedSpend = acc.billedSpend.add(spend);
                totalBilledSpend = totalBilledSpend.add(spend);
            }

            List<Object> apParams = new ArrayList<>(s.params());
            apParams.add(chartCurrency);
            List<Map<String, Object>> apRows = jdbc.queryForList(
                    "SELECT pi.supplier_id, MAX(pi.supplier_code) AS supplier_code, "
                            + "MAX(pi.supplier_name) AS supplier_name, "
                            + "MAX(pi.supplier_vat_registration_status) AS vat_status, "
                            + "MAX(pi.supplier_tax_id) AS pan_number, "
                            + "COALESCE(SUM(pi.balance_amount), 0) AS open_payable "
                            + "FROM purchase_invoices pi "
                            + "WHERE " + s.clause()
                            + " AND pi.status IN ('APPROVED', 'PARTIALLY_PAID') "
                            + "AND pi.balance_amount > 0 AND pi.currency = ? "
                            + "GROUP BY pi.supplier_id",
                    apParams.toArray());

            for (Map<String, Object> r : apRows) {
                Long sid = toLong(r.get("supplier_id"));
                SupplierAccumulator acc = map.computeIfAbsent(sid,
                        id -> new SupplierAccumulator(id, str(r.get("supplier_code")), str(r.get("supplier_name"))));
                acc.applyVatSnapshot(str(r.get("vat_status")), str(r.get("pan_number")));
                acc.openPayable = acc.openPayable.add(toMoney(r.get("open_payable")));
            }
        }

        if (sections.purchaseOrders()) {
            ScopeFilter s = scopeWhere("o", tenantId, companyId, branchId);
            List<Object> poParams = new ArrayList<>(s.params());
            poParams.add(chartCurrency);
            poParams.add(Date.valueOf(from));
            poParams.add(Date.valueOf(to));
            List<Map<String, Object>> poRows = jdbc.queryForList(
                    "SELECT o.supplier_id, MAX(o.supplier_code) AS supplier_code, "
                            + "MAX(o.supplier_name) AS supplier_name, COUNT(*) AS order_count "
                            + "FROM purchase_orders o "
                            + "WHERE " + s.clause()
                            + " AND o.status IN ('APPROVED','PARTIALLY_RECEIVED','RECEIVED','CLOSED') "
                            + "AND o.currency = ? AND o.order_date BETWEEN ? AND ? "
                            + "GROUP BY o.supplier_id",
                    poParams.toArray());
            for (Map<String, Object> r : poRows) {
                Long sid = toLong(r.get("supplier_id"));
                SupplierAccumulator acc = map.computeIfAbsent(sid,
                        id -> new SupplierAccumulator(id, str(r.get("supplier_code")), str(r.get("supplier_name"))));
                acc.orderCount += toLong(r.get("order_count"));
            }
        }

        if (sections.goodsReceipts()) {
            ScopeFilter s = scopeWhere("gr", tenantId, companyId, branchId);
            List<Object> grParams = new ArrayList<>(s.params());
            grParams.add(chartCurrency);
            grParams.add(Date.valueOf(from));
            grParams.add(Date.valueOf(to));
            List<Map<String, Object>> otdRows = jdbc.queryForList(
                    "SELECT gr.supplier_id, MAX(gr.supplier_code) AS supplier_code, "
                            + "MAX(gr.supplier_name) AS supplier_name, "
                            + "COUNT(*) AS grn_with_expected, "
                            + "COALESCE(SUM(CASE WHEN gr.receipt_date <= o.expected_delivery_date THEN 1 ELSE 0 END), 0) AS on_time_count "
                            + "FROM goods_receipts gr "
                            + "JOIN purchase_orders o ON o.id = gr.purchase_order_id "
                            + "AND o.tenant_id = gr.tenant_id AND o.company_id = gr.company_id "
                            + "WHERE " + s.clause()
                            + " AND gr.status = 'POSTED' AND gr.currency = ? "
                            + "AND o.expected_delivery_date IS NOT NULL "
                            + "AND gr.receipt_date BETWEEN ? AND ? "
                            + "GROUP BY gr.supplier_id",
                    grParams.toArray());
            for (Map<String, Object> r : otdRows) {
                Long sid = toLong(r.get("supplier_id"));
                SupplierAccumulator acc = map.computeIfAbsent(sid,
                        id -> new SupplierAccumulator(id, str(r.get("supplier_code")), str(r.get("supplier_name"))));
                acc.grnWithExpected += toLong(r.get("grn_with_expected"));
                acc.grnOnTime += toLong(r.get("on_time_count"));
            }
        }

        if (sections.purchaseReturns()) {
            ScopeFilter s = scopeWhere("pr", tenantId, companyId, branchId);
            List<Object> prParams = new ArrayList<>(s.params());
            prParams.add(chartCurrency);
            prParams.add(Date.valueOf(from));
            prParams.add(Date.valueOf(to));
            List<Map<String, Object>> retRows = jdbc.queryForList(
                    "SELECT pr.supplier_id, MAX(pr.supplier_code) AS supplier_code, "
                            + "MAX(pr.supplier_name) AS supplier_name, "
                            + "COALESCE(SUM(pr.total_amount), 0) AS returned_value "
                            + "FROM purchase_returns pr "
                            + "WHERE " + s.clause()
                            + " AND pr.status = 'POSTED' AND pr.currency = ? "
                            + "AND pr.return_date BETWEEN ? AND ? "
                            + "GROUP BY pr.supplier_id",
                    prParams.toArray());
            for (Map<String, Object> r : retRows) {
                Long sid = toLong(r.get("supplier_id"));
                SupplierAccumulator acc = map.computeIfAbsent(sid,
                        id -> new SupplierAccumulator(id, str(r.get("supplier_code")), str(r.get("supplier_name"))));
                acc.returnedValue = acc.returnedValue.add(toMoney(r.get("returned_value")));
            }
        }

        final BigDecimal spendTotal = totalBilledSpend;
        List<SupplierScorecardRow> sorted = map.values().stream()
                .sorted(Comparator
                        .comparing((SupplierAccumulator a) -> a.billedSpend, Comparator.reverseOrder())
                        .thenComparing(a -> a.openPayable, Comparator.reverseOrder())
                        .thenComparing(a -> a.supplierName))
                .limit(limit)
                .map(a -> a.toRow(spendTotal))
                .toList();

        return new SupplierScorecardResult(totalBilledSpend, sorted);
    }

    private List<ItemSpendRow> loadTopItems(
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
        params.add(limit);

        String sql = "SELECT pil.item_id, MAX(pil.item_code) AS item_code, MAX(pil.item_name) AS item_name, "
                + "MAX(pil.uom_code) AS uom_code, "
                + "COALESCE(SUM(pil.quantity), 0) AS total_qty, "
                + "COALESCE(SUM(pil.line_amount), 0) AS total_spend, "
                + "COUNT(DISTINCT pi.id) AS invoice_count "
                + "FROM purchase_invoice_lines pil "
                + "JOIN purchase_invoices pi ON pi.id = pil.purchase_invoice_id "
                + "AND pi.tenant_id = pil.tenant_id AND pi.company_id = pil.company_id "
                + "WHERE " + s.clause()
                + " AND pi.status <> 'CANCELLED' AND pi.currency = ? "
                + "AND pi.invoice_date BETWEEN ? AND ? "
                + "GROUP BY pil.item_id "
                + "ORDER BY total_spend DESC, total_qty DESC LIMIT ?";

        return jdbc.query(sql, (rs, rowNum) -> {
            BigDecimal qty = toQty(rs.getBigDecimal("total_qty"));
            BigDecimal spend = scaleMoney(rs.getBigDecimal("total_spend"));
            BigDecimal avgPrice = qty.compareTo(BigDecimal.ZERO) > 0
                    ? spend.divide(qty, MONEY_SCALE, RoundingMode.HALF_UP)
                    : scaleMoney(BigDecimal.ZERO);
            return new ItemSpendRow(
                    rs.getLong("item_id"),
                    rs.getString("item_code"),
                    rs.getString("item_name"),
                    rs.getString("uom_code"),
                    qty,
                    spend,
                    avgPrice,
                    rs.getLong("invoice_count")
            );
        }, params.toArray());
    }

    private List<WarehouseSpendRow> loadWarehouseSpend(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate from,
            LocalDate to,
            String chartCurrency
    ) {
        ScopeFilter s = scopeWhere("gr", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(chartCurrency);
        params.add(Date.valueOf(from));
        params.add(Date.valueOf(to));

        String sql = "SELECT gr.warehouse_id, MAX(gr.warehouse_code) AS warehouse_code, "
                + "MAX(gr.warehouse_name) AS warehouse_name, "
                + "COUNT(DISTINCT gr.id) AS receipt_count, "
                + "COALESCE(SUM(grl.line_amount), 0) AS base_value, "
                + "COALESCE(SUM(grl.landed_cost_allocated), 0) AS landed_value "
                + "FROM goods_receipt_lines grl "
                + "JOIN goods_receipts gr ON gr.id = grl.goods_receipt_id "
                + "AND gr.tenant_id = grl.tenant_id AND gr.company_id = grl.company_id "
                + "WHERE " + s.clause()
                + " AND gr.status = 'POSTED' AND gr.currency = ? "
                + "AND gr.receipt_date BETWEEN ? AND ? "
                + "GROUP BY gr.warehouse_id "
                + "ORDER BY base_value DESC";

        List<Map<String, Object>> rows = jdbc.queryForList(sql, params.toArray());
        BigDecimal totalEffective = BigDecimal.ZERO;
        List<WarehouseAccum> list = new ArrayList<>();

        for (Map<String, Object> r : rows) {
            BigDecimal baseVal = toMoney(r.get("base_value"));
            BigDecimal landedVal = toMoney(r.get("landed_value"));
            BigDecimal effective = scaleMoney(baseVal.add(landedVal));
            totalEffective = totalEffective.add(effective);
            list.add(new WarehouseAccum(
                    r.get("warehouse_id") != null ? toLong(r.get("warehouse_id")) : null,
                    str(r.get("warehouse_code")),
                    str(r.get("warehouse_name")),
                    toLong(r.get("receipt_count")),
                    baseVal,
                    landedVal,
                    effective
            ));
        }

        final BigDecimal grandEffective = totalEffective;
        return list.stream()
                .map(w -> new WarehouseSpendRow(
                        w.warehouseId,
                        w.warehouseCode,
                        w.warehouseName.isBlank() ? "Unassigned Warehouse" : w.warehouseName,
                        w.receiptCount,
                        w.receivedValue,
                        w.landedCostAllocated,
                        w.effectiveValue,
                        sharePercent(w.effectiveValue, grandEffective)
                ))
                .toList();
    }

    private LandedCostSummary loadLandedCostSummary(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate from,
            LocalDate to,
            String chartCurrency
    ) {
        ScopeFilter s = scopeWhere("gr", tenantId, companyId, branchId);
        List<Object> baseParams = new ArrayList<>(s.params());
        baseParams.add(chartCurrency);
        baseParams.add(Date.valueOf(from));
        baseParams.add(Date.valueOf(to));

        Map<String, Object> baseRow = jdbc.queryForMap(
                "SELECT COALESCE(SUM(gr.received_amount), 0) AS base_value "
                        + "FROM goods_receipts gr "
                        + "WHERE " + s.clause()
                        + " AND gr.status = 'POSTED' AND gr.currency = ? "
                        + "AND gr.receipt_date BETWEEN ? AND ?",
                baseParams.toArray());
        BigDecimal baseGoodsValue = toMoney(baseRow.get("base_value"));

        List<Map<String, Object>> chargeRows = jdbc.queryForList(
                "SELECT lc.charge_type, COUNT(*) AS charge_count, COALESCE(SUM(lc.amount), 0) AS total_amount "
                        + "FROM goods_receipt_landed_costs lc "
                        + "JOIN goods_receipts gr ON gr.id = lc.goods_receipt_id "
                        + "AND gr.tenant_id = lc.tenant_id AND gr.company_id = lc.company_id "
                        + "WHERE " + s.clause()
                        + " AND gr.status = 'POSTED' AND gr.currency = ? "
                        + "AND gr.receipt_date BETWEEN ? AND ? "
                        + "GROUP BY lc.charge_type "
                        + "ORDER BY total_amount DESC",
                baseParams.toArray());

        BigDecimal totalLanded = scaleMoney(BigDecimal.ZERO);
        for (Map<String, Object> r : chargeRows) {
            totalLanded = totalLanded.add(toMoney(r.get("total_amount")));
        }

        final BigDecimal grandLanded = totalLanded;
        List<LandedCostChargeRow> charges = chargeRows.stream()
                .map(r -> {
                    BigDecimal amt = toMoney(r.get("total_amount"));
                    return new LandedCostChargeRow(
                            str(r.get("charge_type")),
                            toLong(r.get("charge_count")),
                            amt,
                            sharePercent(amt, grandLanded)
                    );
                })
                .toList();

        Double upliftPercent = baseGoodsValue.compareTo(BigDecimal.ZERO) > 0
                ? sharePercent(totalLanded, baseGoodsValue)
                : null;

        return new LandedCostSummary(true, baseGoodsValue, totalLanded, upliftPercent, charges);
    }

    private List<ApAgingBucket> loadApAgingBuckets(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate today,
            String chartCurrency
    ) {
        ScopeFilter s = scopeWhere("pi", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(chartCurrency);

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT pi.invoice_date, pi.due_date, pi.balance_amount "
                        + "FROM purchase_invoices pi "
                        + "WHERE " + s.clause()
                        + " AND pi.status IN ('APPROVED', 'PARTIALLY_PAID') "
                        + "AND pi.balance_amount > 0 AND pi.currency = ?",
                params.toArray());

        AgingAccumulator current = new AgingAccumulator("CURRENT", "Current");
        AgingAccumulator d1_30 = new AgingAccumulator("1_30", "1-30 Days");
        AgingAccumulator d31_60 = new AgingAccumulator("31_60", "31-60 Days");
        AgingAccumulator d61_90 = new AgingAccumulator("61_90", "61-90 Days");
        AgingAccumulator d91_180 = new AgingAccumulator("91_180", "91-180 Days");
        AgingAccumulator d180p = new AgingAccumulator("180_PLUS", "Over 180 Days");
        BigDecimal grandTotal = scaleMoney(BigDecimal.ZERO);

        for (Map<String, Object> r : rows) {
            LocalDate dueDate = toLocalDate(r.get("due_date"));
            LocalDate invoiceDate = toLocalDate(r.get("invoice_date"));
            LocalDate ref = dueDate != null ? dueDate : invoiceDate;
            long overdueDays = ref != null ? ChronoUnit.DAYS.between(ref, today) : 0;
            BigDecimal balance = toMoney(r.get("balance_amount"));
            grandTotal = grandTotal.add(balance);

            if (overdueDays <= 0) {
                current.add(balance);
            } else if (overdueDays <= 30) {
                d1_30.add(balance);
            } else if (overdueDays <= 60) {
                d31_60.add(balance);
            } else if (overdueDays <= 90) {
                d61_90.add(balance);
            } else if (overdueDays <= 180) {
                d91_180.add(balance);
            } else {
                d180p.add(balance);
            }
        }

        final BigDecimal total = grandTotal;
        return List.of(current, d1_30, d31_60, d61_90, d91_180, d180p).stream()
                .map(b -> b.toDto(total))
                .toList();
    }

    private TaxAndSettlementSummary loadTaxAndSettlementSummary(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate from,
            LocalDate to,
            String chartCurrency,
            AuthorizedSections sections
    ) {
        BigDecimal tdsTotal = scaleMoney(BigDecimal.ZERO);
        long grnBackedCount = 0;
        BigDecimal grnBackedAmt = scaleMoney(BigDecimal.ZERO);
        long directCount = 0;
        BigDecimal directAmt = scaleMoney(BigDecimal.ZERO);
        List<TaxCategoryRow> taxCategories = List.of();
        List<PaymentMethodRow> paymentMethods = List.of();

        if (sections.purchaseInvoices()) {
            ScopeFilter s = scopeWhere("pi", tenantId, companyId, branchId);
            List<Object> params = new ArrayList<>(s.params());
            params.add(chartCurrency);
            params.add(Date.valueOf(from));
            params.add(Date.valueOf(to));

            Map<String, Object> invSummary = jdbc.queryForMap(
                    "SELECT "
                            + "COALESCE(SUM(pi.tds_amount), 0) AS tds_total, "
                            + "COALESCE(SUM(CASE WHEN pi.invoice_type = 'DIRECT' THEN 1 ELSE 0 END), 0) AS direct_count, "
                            + "COALESCE(SUM(CASE WHEN pi.invoice_type = 'DIRECT' THEN pi.total_amount ELSE 0 END), 0) AS direct_amt, "
                            + "COALESCE(SUM(CASE WHEN pi.invoice_type <> 'DIRECT' THEN 1 ELSE 0 END), 0) AS grn_count, "
                            + "COALESCE(SUM(CASE WHEN pi.invoice_type <> 'DIRECT' THEN pi.total_amount ELSE 0 END), 0) AS grn_amt "
                            + "FROM purchase_invoices pi WHERE " + s.clause()
                            + " AND pi.status <> 'CANCELLED' AND pi.currency = ? "
                            + "AND pi.invoice_date BETWEEN ? AND ?",
                    params.toArray());

            tdsTotal = toMoney(invSummary.get("tds_total"));
            directCount = toLong(invSummary.get("direct_count"));
            directAmt = toMoney(invSummary.get("direct_amt"));
            grnBackedCount = toLong(invSummary.get("grn_count"));
            grnBackedAmt = toMoney(invSummary.get("grn_amt"));

            taxCategories = jdbc.query(
                    "SELECT pil.tax_category, "
                            + "COALESCE(SUM(pil.line_amount), 0) AS line_amt, "
                            + "COALESCE(SUM(COALESCE(pil.taxable_amount, pil.line_amount)), 0) AS taxable_amt, "
                            + "COALESCE(SUM(COALESCE(pil.tax_amount, 0)), 0) AS tax_amt "
                            + "FROM purchase_invoice_lines pil "
                            + "JOIN purchase_invoices pi ON pi.id = pil.purchase_invoice_id "
                            + "AND pi.tenant_id = pil.tenant_id AND pi.company_id = pil.company_id "
                            + "WHERE " + s.clause()
                            + " AND pi.status <> 'CANCELLED' AND pi.currency = ? "
                            + "AND pi.invoice_date BETWEEN ? AND ? "
                            + "GROUP BY pil.tax_category "
                            + "ORDER BY line_amt DESC",
                    (rs, rowNum) -> new TaxCategoryRow(
                            rs.getString("tax_category"),
                            scaleMoney(rs.getBigDecimal("line_amt")),
                            scaleMoney(rs.getBigDecimal("taxable_amt")),
                            scaleMoney(rs.getBigDecimal("tax_amt"))
                    ),
                    params.toArray());
        }

        if (sections.supplierPayments()) {
            ScopeFilter ps = scopeWhere("sp", tenantId, companyId, branchId);
            List<Object> payParams = new ArrayList<>(ps.params());
            payParams.add(chartCurrency);
            payParams.add(Date.valueOf(from));
            payParams.add(Date.valueOf(to));

            List<Map<String, Object>> payRows = jdbc.queryForList(
                    "SELECT sp.payment_method, COUNT(*) AS payment_count, "
                            + "COALESCE(SUM(sp.amount), 0) AS total_amt "
                            + "FROM supplier_payments sp WHERE " + ps.clause()
                            + " AND sp.status = 'POSTED' AND sp.currency = ? "
                            + "AND sp.payment_date BETWEEN ? AND ? "
                            + "GROUP BY sp.payment_method "
                            + "ORDER BY total_amt DESC",
                    payParams.toArray());

            BigDecimal totalPaid = scaleMoney(BigDecimal.ZERO);
            for (Map<String, Object> r : payRows) {
                totalPaid = totalPaid.add(toMoney(r.get("total_amt")));
            }
            final BigDecimal grandPaid = totalPaid;
            paymentMethods = payRows.stream()
                    .map(r -> {
                        BigDecimal amt = toMoney(r.get("total_amt"));
                        return new PaymentMethodRow(
                                str(r.get("payment_method")),
                                toLong(r.get("payment_count")),
                                amt,
                                sharePercent(amt, grandPaid)
                        );
                    })
                    .toList();
        }

        return new TaxAndSettlementSummary(
                true, tdsTotal, grnBackedCount, grnBackedAmt, directCount, directAmt,
                taxCategories, paymentMethods);
    }

    private List<ThreeWayVarianceRow> loadThreeWayVariances(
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
        params.add(limit);

        String sql = "SELECT pi.id AS invoice_id, pi.invoice_number, pi.invoice_date, "
                + "pi.po_number, pi.grn_number, pi.supplier_name, pi.currency, "
                + "pil.item_code, pil.item_name, pil.uom_code, "
                + "pol.unit_price AS po_unit_price, pil.unit_price AS billed_unit_price, "
                + "grl.received_quantity AS received_qty, pil.quantity AS billed_qty, "
                + "(ABS(pil.unit_price - pol.unit_price) * pil.quantity "
                + "+ ABS(pil.quantity - grl.received_quantity) * pol.unit_price) AS impact_amt "
                + "FROM purchase_invoice_lines pil "
                + "JOIN purchase_invoices pi ON pi.id = pil.purchase_invoice_id "
                + "AND pi.tenant_id = pil.tenant_id AND pi.company_id = pil.company_id "
                + "JOIN goods_receipt_lines grl ON grl.id = pil.goods_receipt_line_id "
                + "AND grl.tenant_id = pil.tenant_id AND grl.company_id = pil.company_id "
                + "JOIN purchase_order_lines pol ON pol.id = grl.purchase_order_line_id "
                + "AND pol.tenant_id = grl.tenant_id AND pol.company_id = grl.company_id "
                + "WHERE " + s.clause()
                + " AND pi.status <> 'CANCELLED' AND pi.currency = ? "
                + "AND pi.invoice_date BETWEEN ? AND ? "
                + "AND (ABS(pil.unit_price - pol.unit_price) > 0.01 "
                + "OR ABS(pil.quantity - grl.received_quantity) > 0.0001) "
                + "ORDER BY impact_amt DESC, pi.invoice_date DESC LIMIT ?";

        return jdbc.query(sql, (rs, rowNum) -> {
            BigDecimal poPrice = scaleMoney(rs.getBigDecimal("po_unit_price"));
            BigDecimal billedPrice = scaleMoney(rs.getBigDecimal("billed_unit_price"));
            BigDecimal priceVar = scaleMoney(billedPrice.subtract(poPrice));
            BigDecimal receivedQty = toQty(rs.getBigDecimal("received_qty"));
            BigDecimal billedQty = toQty(rs.getBigDecimal("billed_qty"));
            BigDecimal qtyVar = billedQty.subtract(receivedQty).setScale(6, RoundingMode.HALF_UP);
            Double priceVarPct = poPrice.compareTo(BigDecimal.ZERO) > 0
                    ? priceVar.multiply(BigDecimal.valueOf(100))
                            .divide(poPrice, 2, RoundingMode.HALF_UP)
                            .doubleValue()
                    : null;
            return new ThreeWayVarianceRow(
                    rs.getLong("invoice_id"),
                    rs.getString("invoice_number"),
                    toLocalDate(rs.getObject("invoice_date")),
                    rs.getString("po_number"),
                    rs.getString("grn_number"),
                    rs.getString("supplier_name"),
                    rs.getString("item_code"),
                    rs.getString("item_name"),
                    rs.getString("uom_code"),
                    normalizeCurrency(rs.getString("currency")),
                    poPrice,
                    billedPrice,
                    priceVar,
                    priceVarPct,
                    receivedQty,
                    billedQty,
                    qtyVar,
                    scaleMoney(rs.getBigDecimal("impact_amt"))
            );
        }, params.toArray());
    }

    private record SupplierScorecardResult(BigDecimal totalBilledSpend, List<SupplierScorecardRow> rows) {}

    private static final class SupplierAccumulator {
        final Long supplierId;
        String supplierCode;
        String supplierName;
        String vatStatus = "UNKNOWN";
        String panNumber = "";
        long orderCount;
        long invoiceCount;
        long grnWithExpected;
        long grnOnTime;
        BigDecimal billedSpend = scaleMoney(BigDecimal.ZERO);
        BigDecimal returnedValue = scaleMoney(BigDecimal.ZERO);
        BigDecimal openPayable = scaleMoney(BigDecimal.ZERO);

        SupplierAccumulator(Long supplierId, String supplierCode, String supplierName) {
            this.supplierId = supplierId;
            this.supplierCode = supplierCode;
            this.supplierName = supplierName;
        }

        void applyVatSnapshot(String status, String pan) {
            if (status != null && !status.isBlank() && "UNKNOWN".equals(this.vatStatus)) {
                this.vatStatus = status;
            }
            if (pan != null && !pan.isBlank() && this.panNumber.isBlank()) {
                this.panNumber = pan;
            }
        }

        SupplierScorecardRow toRow(BigDecimal totalSpend) {
            Double otd = grnWithExpected > 0
                    ? round1(((double) grnOnTime * 100.0) / grnWithExpected)
                    : null;
            Double retRate = billedSpend.compareTo(BigDecimal.ZERO) > 0
                    ? sharePercent(returnedValue, billedSpend)
                    : null;
            return new SupplierScorecardRow(
                    supplierId,
                    supplierCode,
                    supplierName,
                    vatStatus,
                    panNumber,
                    orderCount,
                    invoiceCount,
                    scaleMoney(billedSpend),
                    sharePercent(billedSpend, totalSpend),
                    otd,
                    scaleMoney(returnedValue),
                    retRate,
                    scaleMoney(openPayable)
            );
        }
    }

    private record WarehouseAccum(
            Long warehouseId,
            String warehouseCode,
            String warehouseName,
            long receiptCount,
            BigDecimal receivedValue,
            BigDecimal landedCostAllocated,
            BigDecimal effectiveValue
    ) {}

    private static final class AgingAccumulator {
        final String key;
        final String label;
        long count;
        BigDecimal amount = scaleMoney(BigDecimal.ZERO);

        AgingAccumulator(String key, String label) {
            this.key = key;
            this.label = label;
        }

        void add(BigDecimal balance) {
            count++;
            amount = amount.add(balance);
        }

        ApAgingBucket toDto(BigDecimal grandTotal) {
            return new ApAgingBucket(key, label, count, scaleMoney(amount), sharePercent(amount, grandTotal));
        }
    }
}
