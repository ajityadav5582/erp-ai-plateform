package com.erp.business.pos.analytics;

import com.erp.business.pos.analytics.PosAnalyticsSupport.ScopeFilter;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.AuthorizedSections;
import com.erp.business.pos.analytics.dto.PosBreakdownDto.*;
import com.erp.business.pos.capability.PosCapabilityService;
import com.erp.business.pos.shared.security.PosRegisterPermissions;
import com.erp.business.pos.shared.security.PosSessionPermissions;
import com.erp.business.pos.shared.security.PosTransactionPermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.erp.business.pos.analytics.PosAnalyticsSupport.*;

/**
 * Phase 2 POS breakdown service: product velocity, register/cashier/branch
 * leaderboards, tax/credit mix, and BusinessType-adaptive Hospitality vs.
 * Counter Retail / Services lenses.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PosBreakdownServiceImpl implements PosBreakdownService {

    private static final int MAX_LIMIT = 25;

    private final JdbcTemplate jdbc;
    private final BusinessContextAccessor context;
    private final PosCapabilityService capabilityService;
    private final CompanyRepository companyRepository;

    private BranchScopeGuard branchScopeGuard;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @Override
    @RequiresPermission(
            value = {
                    PosTransactionPermissions.POS_TRANSACTION_VIEW,
                    PosSessionPermissions.POS_SESSION_VIEW,
                    PosRegisterPermissions.POS_REGISTER_VIEW
            },
            logical = RequiresPermission.LogicalOperator.OR
    )
    public PosBreakdownsResponse getBreakdowns(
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
        LocalDate resolvedFrom = from != null ? from : resolvedTo.minusDays(6);
        validateDateWindow(resolvedFrom, resolvedTo);

        int boundedLimit = Math.max(1, Math.min(limit, MAX_LIMIT));
        Long branchId = resolveBranchFilter(branchScopeGuard, requestedBranchId, companyWide);
        boolean isCompanyWide = branchId == null;

        String businessType = resolveBusinessType(companyRepository, tenantId, companyId);
        AuthorizedSections sections = resolveAuthorizedSections(context, capabilityService, businessType);

        List<String> availableCurrencies = sections.transactions()
                ? discoverCurrencies(tenantId, companyId, branchId, resolvedFrom, resolvedTo)
                : List.of(DEFAULT_CURRENCY);
        String chartCurrency = resolveChartCurrency(currency, availableCurrencies);

        BigDecimal totalNetSales = sections.transactions()
                ? loadTotalNetSales(tenantId, companyId, branchId, resolvedFrom, resolvedTo, chartCurrency)
                : scaleMoney(BigDecimal.ZERO);

        List<ItemSalesRow> topItems = sections.transactions()
                ? loadTopItems(tenantId, companyId, branchId, resolvedFrom, resolvedTo, chartCurrency, boundedLimit)
                : List.of();

        List<RegisterPerformanceRow> registers = (sections.registers() || sections.transactions())
                ? loadRegisterPerformance(tenantId, companyId, branchId, resolvedFrom, resolvedTo, chartCurrency, sections)
                : List.of();

        List<CashierScorecardRow> cashiers = sections.transactions()
                ? loadCashierScorecard(tenantId, companyId, branchId, resolvedFrom, resolvedTo, chartCurrency, sections, boundedLimit)
                : List.of();

        List<BranchComparisonRow> branches = sections.transactions()
                ? loadBranchComparison(tenantId, companyId, branchId, resolvedFrom, resolvedTo, chartCurrency)
                : List.of();

        TaxAndCreditSummary taxAndCredit = sections.transactions()
                ? loadTaxAndCredit(tenantId, companyId, branchId, resolvedFrom, resolvedTo, chartCurrency, boundedLimit)
                : new TaxAndCreditSummary(0L, scaleMoney(BigDecimal.ZERO), 0L, scaleMoney(BigDecimal.ZERO),
                        0L, scaleMoney(BigDecimal.ZERO), List.of());

        HospitalityBreakdown hospitality = (sections.hospitality() && sections.transactions())
                ? loadHospitalityBreakdown(tenantId, companyId, branchId, resolvedFrom, resolvedTo, chartCurrency, businessType, boundedLimit)
                : null;

        CounterRetailBreakdown counterRetail = (!sections.hospitality() && sections.transactions())
                ? loadCounterRetailBreakdown(tenantId, companyId, branchId, resolvedFrom, resolvedTo, chartCurrency, boundedLimit)
                : null;

        return new PosBreakdownsResponse(
                resolvedFrom,
                resolvedTo,
                branchId,
                isCompanyWide,
                businessType,
                chartCurrency,
                availableCurrencies,
                sections,
                totalNetSales,
                topItems,
                registers,
                cashiers,
                branches,
                taxAndCredit,
                hospitality,
                counterRetail
        );
    }

    private List<String> discoverCurrencies(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate from,
            LocalDate to
    ) {
        ScopeFilter s = scopeWhere("pt", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(Date.valueOf(from));
        params.add(Date.valueOf(to));
        List<String> raw = jdbc.queryForList(
                "SELECT DISTINCT pt.currency FROM pos_transactions pt "
                        + "WHERE " + s.clause()
                        + " AND pt.status IN ('COMPLETED', 'CREDIT_NOTE') "
                        + "AND pt.transaction_date BETWEEN ? AND ?",
                String.class,
                params.toArray());
        Set<String> set = new LinkedHashSet<>();
        for (String c : raw) set.add(normalizeCurrency(c));
        List<String> list = new ArrayList<>(set);
        list.sort((a, b) -> {
            if (DEFAULT_CURRENCY.equals(a) && !DEFAULT_CURRENCY.equals(b)) return -1;
            if (!DEFAULT_CURRENCY.equals(a) && DEFAULT_CURRENCY.equals(b)) return 1;
            return a.compareTo(b);
        });
        if (list.isEmpty()) list.add(DEFAULT_CURRENCY);
        return list;
    }

    private static String resolveChartCurrency(String requested, List<String> available) {
        if (requested != null && !requested.isBlank()) {
            String norm = requested.trim().toUpperCase(Locale.ROOT);
            if (available.contains(norm)) return norm;
        }
        return available.isEmpty() ? DEFAULT_CURRENCY : available.get(0);
    }

    private BigDecimal loadTotalNetSales(
            Long tenantId, Long companyId, Long branchId, LocalDate from, LocalDate to, String chartCurrency
    ) {
        ScopeFilter s = scopeWhere("pt", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(chartCurrency);
        params.add(Date.valueOf(from));
        params.add(Date.valueOf(to));
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT "
                        + "COALESCE(SUM(CASE WHEN pt.status = 'COMPLETED' THEN pt.total_amount ELSE 0 END), 0) AS gross, "
                        + "COALESCE(SUM(CASE WHEN pt.status = 'CREDIT_NOTE' THEN ABS(pt.total_amount) ELSE 0 END), 0) AS ret "
                        + "FROM pos_transactions pt WHERE " + s.clause()
                        + " AND pt.status IN ('COMPLETED', 'CREDIT_NOTE') "
                        + "AND pt.currency = ? AND pt.transaction_date BETWEEN ? AND ?",
                params.toArray());
        return scaleMoney(toMoney(row.get("gross")).subtract(toMoney(row.get("ret"))));
    }

    private List<ItemSalesRow> loadTopItems(
            Long tenantId, Long companyId, Long branchId, LocalDate from, LocalDate to, String chartCurrency, int limit
    ) {
        ScopeFilter s = scopeWhere("pt", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(chartCurrency);
        params.add(Date.valueOf(from));
        params.add(Date.valueOf(to));

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT ptl.item_id, MAX(ptl.item_code) AS item_code, MAX(ptl.item_name) AS item_name, "
                        + "MAX(ptl.uom_code) AS uom_code, "
                        + "COALESCE(SUM(ptl.quantity), 0) AS units_sold, "
                        + "COUNT(DISTINCT pt.id) AS bill_count, "
                        + "COALESCE(SUM(ptl.line_amount), 0) AS gross_rev, "
                        + "COALESCE(AVG(ptl.discount_percentage), 0) AS avg_disc, "
                        + "SUM(CASE WHEN ptl.barcode IS NOT NULL AND ptl.barcode <> '' THEN 1 ELSE 0 END) AS scanned_lines, "
                        + "COUNT(*) AS total_lines "
                        + "FROM pos_transaction_lines ptl "
                        + "JOIN pos_transactions pt ON pt.id = ptl.pos_transaction_id "
                        + "AND pt.tenant_id = ptl.tenant_id AND pt.company_id = ptl.company_id "
                        + "WHERE " + s.clause()
                        + " AND pt.status = 'COMPLETED' AND pt.currency = ? "
                        + "AND pt.transaction_date BETWEEN ? AND ? "
                        + "GROUP BY ptl.item_id "
                        + "ORDER BY gross_rev DESC",
                params.toArray());

        BigDecimal totalItemRev = rows.stream()
                .map(r -> toMoney(r.get("gross_rev")))
                .reduce(scaleMoney(BigDecimal.ZERO), BigDecimal::add);

        List<ItemSalesRow> out = new ArrayList<>(Math.min(limit, rows.size()));
        for (int i = 0; i < Math.min(limit, rows.size()); i++) {
            Map<String, Object> r = rows.get(i);
            BigDecimal rev = toMoney(r.get("gross_rev"));
            long scanned = toLongPrimitive(r.get("scanned_lines"));
            long totalLines = toLongPrimitive(r.get("total_lines"));
            out.add(new ItemSalesRow(
                    toLong(r.get("item_id")),
                    str(r.get("item_code")),
                    str(r.get("item_name")),
                    str(r.get("uom_code")),
                    toQty(r.get("units_sold")),
                    toLongPrimitive(r.get("bill_count")),
                    rev,
                    round1(toDouble(r.get("avg_disc"))),
                    sharePercent(rev, totalItemRev),
                    ratePercent(scanned, totalLines)
            ));
        }
        return out;
    }

    private List<RegisterPerformanceRow> loadRegisterPerformance(
            Long tenantId, Long companyId, Long branchId, LocalDate from, LocalDate to,
            String chartCurrency, AuthorizedSections sections
    ) {
        ScopeFilter rs = scopeWhere("pr", tenantId, companyId, branchId);
        List<Map<String, Object>> regRows = jdbc.queryForList(
                "SELECT pr.id, pr.register_code, pr.register_name, pr.branch_id, "
                        + "pr.warehouse_name, pr.status, pr.current_session_id "
                        + "FROM pos_registers pr WHERE " + rs.clause()
                        + " ORDER BY pr.register_name ASC",
                rs.params().toArray());

        Map<Long, RegisterAcc> map = new LinkedHashMap<>();
        for (Map<String, Object> r : regRows) {
            Long id = toLong(r.get("id"));
            map.put(id, new RegisterAcc(
                    id, str(r.get("register_code")), str(r.get("register_name")),
                    toLong(r.get("branch_id")), str(r.get("warehouse_name")),
                    str(r.get("status")), r.get("current_session_id") != null
            ));
        }

        BigDecimal totalNet = scaleMoney(BigDecimal.ZERO);
        if (sections.transactions()) {
            ScopeFilter ts = scopeWhere("pt", tenantId, companyId, branchId);
            List<Object> params = new ArrayList<>(ts.params());
            params.add(chartCurrency);
            params.add(Date.valueOf(from));
            params.add(Date.valueOf(to));

            List<Map<String, Object>> txRows = jdbc.queryForList(
                    "SELECT pt.register_id, pt.status, COUNT(*) AS cnt, COALESCE(SUM(pt.total_amount), 0) AS amt "
                            + "FROM pos_transactions pt WHERE " + ts.clause()
                            + " AND pt.status IN ('COMPLETED', 'CREDIT_NOTE', 'VOIDED') "
                            + "AND pt.currency = ? AND pt.transaction_date BETWEEN ? AND ? "
                            + "GROUP BY pt.register_id, pt.status",
                    params.toArray());

            for (Map<String, Object> r : txRows) {
                Long regId = toLong(r.get("register_id"));
                if (regId == null) continue;
                RegisterAcc acc = map.computeIfAbsent(regId,
                        id -> new RegisterAcc(id, "REG-" + id, "Register #" + id, branchId, "", "ACTIVE", false));
                String status = str(r.get("status"));
                long cnt = toLongPrimitive(r.get("cnt"));
                BigDecimal amt = toMoney(r.get("amt"));
                switch (status) {
                    case "COMPLETED" -> {
                        acc.billCount += cnt;
                        acc.netSales = acc.netSales.add(amt);
                        totalNet = totalNet.add(amt);
                    }
                    case "CREDIT_NOTE" -> {
                        acc.netSales = acc.netSales.subtract(amt.abs());
                        totalNet = totalNet.subtract(amt.abs());
                    }
                    case "VOIDED" -> acc.voidCount += cnt;
                    default -> {
                    }
                }
            }
        }

        final BigDecimal denom = scaleMoney(totalNet);
        return map.values().stream()
                .map(acc -> {
                    BigDecimal net = scaleMoney(acc.netSales);
                    BigDecimal atv = acc.billCount > 0
                            ? net.divide(BigDecimal.valueOf(acc.billCount), MONEY_SCALE, RoundingMode.HALF_UP)
                            : scaleMoney(BigDecimal.ZERO);
                    return new RegisterPerformanceRow(
                            acc.id, acc.code, acc.name, acc.branchId, acc.warehouseName,
                            acc.status, acc.hasOpenSession, acc.billCount, acc.voidCount,
                            net, atv, sharePercent(net.max(BigDecimal.ZERO), denom)
                    );
                })
                .sorted(Comparator.comparing(RegisterPerformanceRow::netSales, Comparator.reverseOrder()))
                .toList();
    }

    private List<CashierScorecardRow> loadCashierScorecard(
            Long tenantId, Long companyId, Long branchId, LocalDate from, LocalDate to,
            String chartCurrency, AuthorizedSections sections, int limit
    ) {
        ScopeFilter s = scopeWhere("pt", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(chartCurrency);
        params.add(Date.valueOf(from));
        params.add(Date.valueOf(to));

        List<Map<String, Object>> txRows = jdbc.queryForList(
                "SELECT pt.cashier_id, MAX(pt.cashier_name) AS cashier_name, pt.status, "
                        + "COUNT(*) AS cnt, COALESCE(SUM(pt.total_amount), 0) AS amt, "
                        + "COALESCE(SUM(pt.discount_amount), 0) AS disc "
                        + "FROM pos_transactions pt WHERE " + s.clause()
                        + " AND pt.status IN ('COMPLETED', 'VOIDED') "
                        + "AND pt.currency = ? AND pt.transaction_date BETWEEN ? AND ? "
                        + "GROUP BY pt.cashier_id, pt.status",
                params.toArray());

        Map<String, CashierAcc> map = new HashMap<>();
        for (Map<String, Object> r : txRows) {
            String cid = str(r.get("cashier_id"));
            CashierAcc acc = map.computeIfAbsent(cid, id -> new CashierAcc(id, str(r.get("cashier_name"))));
            if ("COMPLETED".equals(str(r.get("status")))) {
                acc.completedBills += toLongPrimitive(r.get("cnt"));
                acc.grossSales = acc.grossSales.add(toMoney(r.get("amt")));
                acc.discountAmount = acc.discountAmount.add(toMoney(r.get("disc")));
            } else if ("VOIDED".equals(str(r.get("status")))) {
                acc.voidCount += toLongPrimitive(r.get("cnt"));
            }
        }

        if (sections.sessions()) {
            ScopeFilter ss = scopeWhere("ps", tenantId, companyId, branchId);
            List<Object> sp = new ArrayList<>(ss.params());
            sp.add(Timestamp.from(from.atStartOfDay().toInstant(ZoneOffset.UTC)));
            sp.add(Timestamp.from(to.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)));
            List<Map<String, Object>> sRows = jdbc.queryForList(
                    "SELECT ps.cashier_id, MAX(ps.cashier_name) AS cashier_name, "
                            + "COUNT(*) AS sess_cnt, COALESCE(SUM(ps.cash_variance), 0) AS var_sum "
                            + "FROM pos_sessions ps WHERE " + ss.clause()
                            + " AND ps.opened_at >= ? AND ps.opened_at < ? "
                            + "GROUP BY ps.cashier_id",
                    sp.toArray());
            for (Map<String, Object> r : sRows) {
                String cid = str(r.get("cashier_id"));
                CashierAcc acc = map.computeIfAbsent(cid, id -> new CashierAcc(id, str(r.get("cashier_name"))));
                acc.sessionsCount = toLongPrimitive(r.get("sess_cnt"));
                acc.netCashVariance = toMoney(r.get("var_sum"));
            }
        }

        return map.values().stream()
                .map(c -> {
                    BigDecimal atv = c.completedBills > 0
                            ? c.grossSales.divide(BigDecimal.valueOf(c.completedBills), MONEY_SCALE, RoundingMode.HALF_UP)
                            : scaleMoney(BigDecimal.ZERO);
                    return new CashierScorecardRow(
                            c.cashierId,
                            c.cashierName.isBlank() ? c.cashierId : c.cashierName,
                            c.completedBills,
                            c.voidCount,
                            ratePercent(c.voidCount, c.completedBills + c.voidCount),
                            scaleMoney(c.grossSales),
                            scaleMoney(c.discountAmount),
                            atv,
                            c.sessionsCount,
                            scaleMoney(c.netCashVariance)
                    );
                })
                .sorted(Comparator.comparing(CashierScorecardRow::grossSales, Comparator.reverseOrder()))
                .limit(limit)
                .toList();
    }

    private List<BranchComparisonRow> loadBranchComparison(
            Long tenantId, Long companyId, Long branchId, LocalDate from, LocalDate to, String chartCurrency
    ) {
        ScopeFilter s = scopeWhere("pt", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(chartCurrency);
        params.add(Date.valueOf(from));
        params.add(Date.valueOf(to));

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT pt.branch_id, pt.status, COUNT(*) AS cnt, COALESCE(SUM(pt.total_amount), 0) AS amt "
                        + "FROM pos_transactions pt WHERE " + s.clause()
                        + " AND pt.status IN ('COMPLETED', 'CREDIT_NOTE', 'VOIDED') "
                        + "AND pt.currency = ? AND pt.transaction_date BETWEEN ? AND ? "
                        + "GROUP BY pt.branch_id, pt.status",
                params.toArray());

        Map<Long, BranchAcc> branches = new LinkedHashMap<>();
        BigDecimal totalNet = scaleMoney(BigDecimal.ZERO);
        for (Map<String, Object> r : rows) {
            Long bid = toLong(r.get("branch_id"));
            BranchAcc acc = branches.computeIfAbsent(bid, BranchAcc::new);
            String st = str(r.get("status"));
            long cnt = toLongPrimitive(r.get("cnt"));
            BigDecimal amt = toMoney(r.get("amt"));
            switch (st) {
                case "COMPLETED" -> {
                    acc.completed += cnt;
                    acc.gross = acc.gross.add(amt);
                    totalNet = totalNet.add(amt);
                }
                case "CREDIT_NOTE" -> {
                    acc.returns += cnt;
                    acc.retAmt = acc.retAmt.add(amt.abs());
                    totalNet = totalNet.subtract(amt.abs());
                }
                case "VOIDED" -> acc.voids += cnt;
                default -> {
                }
            }
        }

        final BigDecimal denom = scaleMoney(totalNet);
        return branches.values().stream()
                .map(b -> {
                    BigDecimal net = scaleMoney(b.gross.subtract(b.retAmt));
                    BigDecimal atv = b.completed > 0
                            ? b.gross.divide(BigDecimal.valueOf(b.completed), MONEY_SCALE, RoundingMode.HALF_UP)
                            : scaleMoney(BigDecimal.ZERO);
                    return new BranchComparisonRow(
                            b.branchId,
                            b.completed,
                            b.voids,
                            b.returns,
                            scaleMoney(b.gross),
                            net,
                            atv,
                            sharePercent(net.max(BigDecimal.ZERO), denom)
                    );
                })
                .sorted(Comparator.comparing(BranchComparisonRow::netSales, Comparator.reverseOrder()))
                .toList();
    }

    private TaxAndCreditSummary loadTaxAndCredit(
            Long tenantId, Long companyId, Long branchId, LocalDate from, LocalDate to,
            String chartCurrency, int limit
    ) {
        ScopeFilter s = scopeWhere("pt", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(chartCurrency);
        params.add(Date.valueOf(from));
        params.add(Date.valueOf(to));

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT "
                        + "SUM(CASE WHEN pt.is_tax_invoice = TRUE THEN 1 ELSE 0 END) AS tax_cnt, "
                        + "COALESCE(SUM(CASE WHEN pt.is_tax_invoice = TRUE THEN pt.total_amount ELSE 0 END), 0) AS tax_amt, "
                        + "SUM(CASE WHEN pt.is_tax_invoice = FALSE THEN 1 ELSE 0 END) AS nontax_cnt, "
                        + "COALESCE(SUM(CASE WHEN pt.is_tax_invoice = FALSE THEN pt.total_amount ELSE 0 END), 0) AS nontax_amt, "
                        + "SUM(CASE WHEN pt.payment_method = 'CREDIT' THEN 1 ELSE 0 END) AS cred_cnt, "
                        + "COALESCE(SUM(CASE WHEN pt.payment_method = 'CREDIT' THEN pt.total_amount ELSE 0 END), 0) AS cred_amt "
                        + "FROM pos_transactions pt WHERE " + s.clause()
                        + " AND pt.status = 'COMPLETED' AND pt.currency = ? "
                        + "AND pt.transaction_date BETWEEN ? AND ?",
                params.toArray());

        List<Object> custParams = new ArrayList<>(params);
        custParams.add(Math.min(limit, 5));
        List<Map<String, Object>> custRows = jdbc.queryForList(
                "SELECT pt.customer_id, MAX(pt.customer_name) AS customer_name, "
                        + "COUNT(*) AS cnt, COALESCE(SUM(pt.total_amount), 0) AS amt "
                        + "FROM pos_transactions pt WHERE " + s.clause()
                        + " AND pt.status = 'COMPLETED' AND pt.payment_method = 'CREDIT' "
                        + "AND pt.currency = ? AND pt.transaction_date BETWEEN ? AND ? "
                        + "GROUP BY pt.customer_id, pt.customer_name "
                        + "ORDER BY amt DESC LIMIT ?",
                custParams.toArray());

        List<CreditCustomerRow> topCustomers = custRows.stream()
                .map(r -> new CreditCustomerRow(
                        toLong(r.get("customer_id")),
                        str(r.get("customer_name")),
                        toLongPrimitive(r.get("cnt")),
                        toMoney(r.get("amt"))
                ))
                .toList();

        return new TaxAndCreditSummary(
                toLongPrimitive(row.get("tax_cnt")),
                toMoney(row.get("tax_amt")),
                toLongPrimitive(row.get("nontax_cnt")),
                toMoney(row.get("nontax_amt")),
                toLongPrimitive(row.get("cred_cnt")),
                toMoney(row.get("cred_amt")),
                topCustomers
        );
    }

    private HospitalityBreakdown loadHospitalityBreakdown(
            Long tenantId, Long companyId, Long branchId, LocalDate from, LocalDate to,
            String chartCurrency, String businessType, int limit
    ) {
        ScopeFilter ts = scopeWhere("pt", tenantId, companyId, branchId);
        List<Object> txParams = new ArrayList<>(ts.params());
        txParams.add(chartCurrency);
        txParams.add(Date.valueOf(from));
        txParams.add(Date.valueOf(to));

        List<Map<String, Object>> channelRows = jdbc.queryForList(
                "SELECT COALESCE(NULLIF(TRIM(pt.order_type), ''), 'DINE_IN') AS channel, "
                        + "COUNT(*) AS cnt, "
                        + "COALESCE(SUM(pt.total_amount), 0) AS sales_amt, "
                        + "COALESCE(SUM(pt.service_charge_amount), 0) AS svc_amt, "
                        + "COALESCE(SUM(pt.delivery_charge), 0) AS del_amt "
                        + "FROM pos_transactions pt WHERE " + ts.clause()
                        + " AND pt.status = 'COMPLETED' AND pt.currency = ? "
                        + "AND pt.transaction_date BETWEEN ? AND ? "
                        + "GROUP BY 1 ORDER BY sales_amt DESC",
                txParams.toArray());

        BigDecimal totalChanSales = channelRows.stream()
                .map(r -> toMoney(r.get("sales_amt")))
                .reduce(scaleMoney(BigDecimal.ZERO), BigDecimal::add);

        List<OrderChannelRow> channels = channelRows.stream()
                .map(r -> {
                    BigDecimal amt = toMoney(r.get("sales_amt"));
                    return new OrderChannelRow(
                            str(r.get("channel")).toUpperCase(Locale.ROOT),
                            toLongPrimitive(r.get("cnt")),
                            amt,
                            toMoney(r.get("svc_amt")),
                            toMoney(r.get("del_amt")),
                            sharePercent(amt, totalChanSales)
                    );
                })
                .toList();

        List<Object> partnerParams = new ArrayList<>(txParams);
        partnerParams.add(Math.min(limit, 8));
        List<Map<String, Object>> partnerRows = jdbc.queryForList(
                "SELECT pt.delivery_partner, COUNT(*) AS cnt, COALESCE(SUM(pt.total_amount), 0) AS amt "
                        + "FROM pos_transactions pt WHERE " + ts.clause()
                        + " AND pt.status = 'COMPLETED' AND pt.delivery_partner IS NOT NULL "
                        + "AND TRIM(pt.delivery_partner) <> '' AND pt.currency = ? "
                        + "AND pt.transaction_date BETWEEN ? AND ? "
                        + "GROUP BY pt.delivery_partner ORDER BY amt DESC LIMIT ?",
                partnerParams.toArray());

        List<DeliveryPartnerRow> partners = partnerRows.stream()
                .map(r -> new DeliveryPartnerRow(
                        str(r.get("delivery_partner")),
                        toLongPrimitive(r.get("cnt")),
                        toMoney(r.get("amt"))
                ))
                .toList();

        // Floor occupancy & average dining duration
        ScopeFilter tblScope = scopeWhere("ptb", tenantId, companyId, branchId);
        List<Map<String, Object>> tblRows = jdbc.queryForList(
                "SELECT ptb.status, COUNT(*) AS cnt, COALESCE(SUM(ptb.capacity), 0) AS seats "
                        + "FROM pos_tables ptb WHERE " + tblScope.clause() + " GROUP BY ptb.status",
                tblScope.params().toArray());

        long totalTables = 0, freeTables = 0, occupiedTables = 0, orderedTables = 0, billingTables = 0, cleaningTables = 0, totalSeats = 0;
        for (Map<String, Object> r : tblRows) {
            long cnt = toLongPrimitive(r.get("cnt"));
            long seats = toLongPrimitive(r.get("seats"));
            totalTables += cnt;
            totalSeats += seats;
            switch (str(r.get("status")).toUpperCase(Locale.ROOT)) {
                case "FREE" -> freeTables += cnt;
                case "OCCUPIED" -> occupiedTables += cnt;
                case "ORDERED" -> orderedTables += cnt;
                case "BILLING" -> billingTables += cnt;
                case "CLEANING" -> cleaningTables += cnt;
                default -> {
                }
            }
        }

        List<Object> tsParams = new ArrayList<>(tblScope.params());
        tsParams.add(Timestamp.from(from.atStartOfDay().toInstant(ZoneOffset.UTC)));
        tsParams.add(Timestamp.from(to.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)));
        Map<String, Object> turnRow = jdbc.queryForMap(
                "SELECT COUNT(*) AS closed_cnt, "
                        + "AVG(EXTRACT(EPOCH FROM (pts.closed_at - pts.opened_at)) / 60.0) AS avg_mins "
                        + "FROM pos_table_sessions pts "
                        + "JOIN pos_tables ptb ON ptb.id = pts.table_id AND ptb.tenant_id = pts.tenant_id AND ptb.company_id = pts.company_id "
                        + "WHERE " + tblScope.clause()
                        + " AND pts.closed_at IS NOT NULL AND pts.opened_at >= ? AND pts.opened_at < ?",
                tsParams.toArray());
        Double avgDiningMins = turnRow.get("avg_mins") != null ? round1(toDouble(turnRow.get("avg_mins"))) : null;

        TableFloorSummary tableFloor = new TableFloorSummary(
                totalTables, freeTables, occupiedTables, orderedTables, billingTables, cleaningTables,
                totalSeats, toLongPrimitive(turnRow.get("closed_cnt")), avgDiningMins
        );

        // Kitchen station load & modifiers
        ScopeFilter koScope = scopeWhere("pko", tenantId, companyId, branchId);
        List<Object> koParams = new ArrayList<>(koScope.params());
        koParams.add(Timestamp.from(from.atStartOfDay().toInstant(ZoneOffset.UTC)));
        koParams.add(Timestamp.from(to.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)));

        List<Map<String, Object>> stRows = jdbc.queryForList(
                "SELECT COALESCE(NULLIF(TRIM(pkol.station), ''), 'KITCHEN') AS station, "
                        + "COUNT(*) AS line_cnt, COALESCE(SUM(pkol.quantity), 0) AS qty_sum, "
                        + "COALESCE(SUM(COALESCE(pkol.modifier_price, 0) * pkol.quantity), 0) AS mod_rev, "
                        + "SUM(CASE WHEN pko.status IN ('PENDING', 'PREPARING', 'READY') THEN 1 ELSE 0 END) AS active_cnt "
                        + "FROM pos_kitchen_order_lines pkol "
                        + "JOIN pos_kitchen_orders pko ON pko.id = pkol.kitchen_order_id "
                        + "AND pko.tenant_id = pkol.tenant_id AND pko.company_id = pkol.company_id "
                        + "WHERE " + koScope.clause()
                        + " AND pko.status <> 'CANCELLED' "
                        + "AND pko.fired_at >= ? AND pko.fired_at < ? "
                        + "GROUP BY 1 ORDER BY qty_sum DESC",
                koParams.toArray());

        List<KitchenStationRow> kitchenStations = stRows.stream()
                .map(r -> new KitchenStationRow(
                        str(r.get("station")).toUpperCase(Locale.ROOT),
                        toLongPrimitive(r.get("line_cnt")),
                        toQty(r.get("qty_sum")),
                        toMoney(r.get("mod_rev")),
                        toLongPrimitive(r.get("active_cnt"))
                ))
                .toList();

        List<Object> wParams = new ArrayList<>(koParams);
        wParams.add(Math.min(limit, 8));
        List<Map<String, Object>> waiterRows = jdbc.queryForList(
                "SELECT pko.waiter, COUNT(*) AS kot_cnt, "
                        + "SUM(CASE WHEN pko.status = 'SERVED' THEN 1 ELSE 0 END) AS served_cnt, "
                        + "SUM(CASE WHEN pko.status = 'CANCELLED' THEN 1 ELSE 0 END) AS cancel_cnt "
                        + "FROM pos_kitchen_orders pko WHERE " + koScope.clause()
                        + " AND pko.waiter IS NOT NULL AND TRIM(pko.waiter) <> '' "
                        + "AND pko.fired_at >= ? AND pko.fired_at < ? "
                        + "GROUP BY pko.waiter ORDER BY kot_cnt DESC LIMIT ?",
                wParams.toArray());

        List<WaiterPerformanceRow> waiters = waiterRows.stream()
                .map(r -> new WaiterPerformanceRow(
                        str(r.get("waiter")),
                        toLongPrimitive(r.get("kot_cnt")),
                        toLongPrimitive(r.get("served_cnt")),
                        toLongPrimitive(r.get("cancel_cnt"))
                ))
                .toList();

        RoomChargeSummary roomSummary = null;
        Map<String, Object> roomRow = jdbc.queryForMap(
                "SELECT COUNT(*) AS cnt, COALESCE(SUM(pt.total_amount), 0) AS amt, "
                        + "COUNT(DISTINCT NULLIF(TRIM(pt.room_number), '')) AS rooms "
                        + "FROM pos_transactions pt WHERE " + ts.clause()
                        + " AND pt.status = 'COMPLETED' "
                        + "AND (pt.payment_method = 'ROOM_CHARGE' OR (pt.room_number IS NOT NULL AND TRIM(pt.room_number) <> '')) "
                        + "AND pt.currency = ? AND pt.transaction_date BETWEEN ? AND ?",
                txParams.toArray());
        long roomCount = toLongPrimitive(roomRow.get("cnt"));
        if ("HOTEL".equalsIgnoreCase(businessType) || roomCount > 0) {
            roomSummary = new RoomChargeSummary(
                    roomCount,
                    toMoney(roomRow.get("amt")),
                    toLongPrimitive(roomRow.get("rooms"))
            );
        }

        return new HospitalityBreakdown(channels, partners, tableFloor, kitchenStations, waiters, roomSummary);
    }

    private CounterRetailBreakdown loadCounterRetailBreakdown(
            Long tenantId, Long companyId, Long branchId, LocalDate from, LocalDate to,
            String chartCurrency, int limit
    ) {
        ScopeFilter s = scopeWhere("pt", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(chartCurrency);
        params.add(Date.valueOf(from));
        params.add(Date.valueOf(to));

        Map<String, Object> bRow = jdbc.queryForMap(
                "SELECT COUNT(*) AS bill_cnt, "
                        + "SUM(CASE WHEN line_cnt = 1 THEN 1 ELSE 0 END) AS single_cnt, "
                        + "SUM(CASE WHEN line_cnt > 1 THEN 1 ELSE 0 END) AS multi_cnt, "
                        + "COALESCE(SUM(line_cnt), 0) AS total_lines, "
                        + "COALESCE(SUM(unit_sum), 0) AS total_units, "
                        + "COALESCE(SUM(scanned_cnt), 0) AS scanned_lines, "
                        + "COALESCE(SUM(manual_cnt), 0) AS manual_lines "
                        + "FROM ("
                        + "  SELECT pt.id, COUNT(ptl.id) AS line_cnt, "
                        + "  COALESCE(SUM(ptl.quantity), 0) AS unit_sum, "
                        + "  SUM(CASE WHEN ptl.barcode IS NOT NULL AND TRIM(ptl.barcode) <> '' THEN 1 ELSE 0 END) AS scanned_cnt, "
                        + "  SUM(CASE WHEN ptl.barcode IS NULL OR TRIM(ptl.barcode) = '' THEN 1 ELSE 0 END) AS manual_cnt "
                        + "  FROM pos_transactions pt "
                        + "  LEFT JOIN pos_transaction_lines ptl ON ptl.pos_transaction_id = pt.id "
                        + "  WHERE " + s.clause()
                        + "  AND pt.status = 'COMPLETED' AND pt.currency = ? "
                        + "  AND pt.transaction_date BETWEEN ? AND ? "
                        + "  GROUP BY pt.id"
                        + ") sub",
                params.toArray());

        long totalBills = toLongPrimitive(bRow.get("bill_cnt"));
        long totalLines = toLongPrimitive(bRow.get("total_lines"));
        BigDecimal totalUnits = toQty(bRow.get("total_units"));
        long scannedLines = toLongPrimitive(bRow.get("scanned_lines"));
        long manualLines = toLongPrimitive(bRow.get("manual_lines"));

        double avgLines = totalBills > 0 ? round1((double) totalLines / totalBills) : 0.0;
        double avgUnits = totalBills > 0 ? round1(totalUnits.doubleValue() / totalBills) : 0.0;

        List<Object> parkedParams = new ArrayList<>(s.params());
        parkedParams.add(Date.valueOf(from));
        parkedParams.add(Date.valueOf(to));
        Map<String, Object> parkedRow = jdbc.queryForMap(
                "SELECT COUNT(*) AS parked_cnt FROM pos_transactions pt "
                        + "WHERE " + s.clause()
                        + " AND pt.status = 'OPEN' AND pt.transaction_date BETWEEN ? AND ?",
                parkedParams.toArray());

        // pos_quick_items is scoped by tenant + company (shared across branch registers when register_id is null)
        Map<String, Object> qiRow = jdbc.queryForMap(
                "SELECT COUNT(*) AS cnt FROM pos_quick_items pqi "
                        + "WHERE pqi.tenant_id = ? AND pqi.company_id = ? AND pqi.is_active = TRUE",
                tenantId, companyId);
        long quickTileCount = toLongPrimitive(qiRow.get("cnt"));

        BasketMetricsSummary basket = new BasketMetricsSummary(
                totalBills,
                avgLines,
                avgUnits,
                toLongPrimitive(bRow.get("single_cnt")),
                toLongPrimitive(bRow.get("multi_cnt")),
                toLongPrimitive(parkedRow.get("parked_cnt")),
                scannedLines,
                manualLines,
                ratePercent(scannedLines, scannedLines + manualLines),
                quickTileCount
        );

        List<Object> retParams = new ArrayList<>(params);
        retParams.add(Math.min(limit, 8));
        List<Map<String, Object>> retRows = jdbc.queryForList(
                "SELECT ptl.item_id, MAX(ptl.item_code) AS item_code, MAX(ptl.item_name) AS item_name, "
                        + "COALESCE(SUM(ABS(ptl.quantity)), 0) AS ret_qty, "
                        + "COALESCE(SUM(ABS(ptl.line_amount)), 0) AS ret_amt, "
                        + "COUNT(DISTINCT pt.id) AS evt_cnt "
                        + "FROM pos_transaction_lines ptl "
                        + "JOIN pos_transactions pt ON pt.id = ptl.pos_transaction_id "
                        + "AND pt.tenant_id = ptl.tenant_id AND pt.company_id = ptl.company_id "
                        + "WHERE " + s.clause()
                        + " AND pt.status IN ('CREDIT_NOTE', 'VOIDED') AND pt.currency = ? "
                        + "AND pt.transaction_date BETWEEN ? AND ? "
                        + "GROUP BY ptl.item_id ORDER BY ret_amt DESC LIMIT ?",
                retParams.toArray());

        List<HighReturnItemRow> highReturnItems = retRows.stream()
                .map(r -> new HighReturnItemRow(
                        toLong(r.get("item_id")),
                        str(r.get("item_code")),
                        str(r.get("item_name")),
                        toQty(r.get("ret_qty")),
                        toMoney(r.get("ret_amt")),
                        toLongPrimitive(r.get("evt_cnt"))
                ))
                .toList();

        return new CounterRetailBreakdown(basket, highReturnItems);
    }

    private static BigDecimal toQty(Object val) {
        if (val == null) return BigDecimal.ZERO;
        if (val instanceof BigDecimal bd) return bd.setScale(3, RoundingMode.HALF_UP);
        if (val instanceof Number n) return BigDecimal.valueOf(n.doubleValue()).setScale(3, RoundingMode.HALF_UP);
        return new BigDecimal(val.toString()).setScale(3, RoundingMode.HALF_UP);
    }

    private static double toDouble(Object val) {
        if (val == null) return 0.0;
        if (val instanceof Number n) return n.doubleValue();
        return Double.parseDouble(val.toString());
    }

    private static final class RegisterAcc {
        final Long id;
        final String code;
        final String name;
        final Long branchId;
        final String warehouseName;
        final String status;
        final boolean hasOpenSession;
        long billCount;
        long voidCount;
        BigDecimal netSales = scaleMoney(BigDecimal.ZERO);

        RegisterAcc(Long id, String code, String name, Long branchId,
                    String warehouseName, String status, boolean hasOpenSession) {
            this.id = id;
            this.code = code;
            this.name = name;
            this.branchId = branchId;
            this.warehouseName = warehouseName;
            this.status = status;
            this.hasOpenSession = hasOpenSession;
        }
    }

    private static final class CashierAcc {
        final String cashierId;
        final String cashierName;
        long completedBills;
        long voidCount;
        BigDecimal grossSales = scaleMoney(BigDecimal.ZERO);
        BigDecimal discountAmount = scaleMoney(BigDecimal.ZERO);
        long sessionsCount;
        BigDecimal netCashVariance = scaleMoney(BigDecimal.ZERO);

        CashierAcc(String cashierId, String cashierName) {
            this.cashierId = cashierId;
            this.cashierName = cashierName;
        }
    }

    private static final class BranchAcc {
        final Long branchId;
        long completed;
        long voids;
        long returns;
        BigDecimal gross = scaleMoney(BigDecimal.ZERO);
        BigDecimal retAmt = scaleMoney(BigDecimal.ZERO);

        BranchAcc(Long branchId) {
            this.branchId = branchId;
        }
    }
}
