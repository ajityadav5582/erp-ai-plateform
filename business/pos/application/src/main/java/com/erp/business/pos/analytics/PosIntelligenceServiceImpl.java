package com.erp.business.pos.analytics;

import com.erp.business.inventory.interfaces.stock.StockBalanceService;
import com.erp.business.pos.analytics.PosAnalyticsSupport.ScopeFilter;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.AuthorizedSections;
import com.erp.business.pos.analytics.dto.PosIntelligenceDto.BranchPosVelocityRow;
import com.erp.business.pos.analytics.dto.PosIntelligenceDto.DayOfWeekSalesRow;
import com.erp.business.pos.analytics.dto.PosIntelligenceDto.PosIntelligenceResponse;
import com.erp.business.pos.analytics.dto.PosIntelligenceDto.SalesForecastSummary;
import com.erp.business.pos.analytics.dto.PosIntelligenceDto.ShrinkageRiskAlert;
import com.erp.business.pos.analytics.dto.PosIntelligenceDto.StockoutRiskRow;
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
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.TextStyle;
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

import static com.erp.business.pos.analytics.PosAnalyticsSupport.*;

/**
 * Phase 3 POS predictive and anomaly intelligence service: sales run-rate &amp;
 * day-of-week seasonality forecasts, branch velocity benchmarking, shrinkage/leakage
 * risk scoring, and top-mover stockout days-of-cover warnings.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PosIntelligenceServiceImpl implements PosIntelligenceService {

    private static final int MAX_LIMIT = 20;
    private static final double MIN_CASHIER_VOID_PERCENT = 10.0;
    private static final double HIGH_CASHIER_VOID_PERCENT = 20.0;
    private static final BigDecimal MIN_CASH_VARIANCE = new BigDecimal("100");
    private static final BigDecimal HIGH_CASH_VARIANCE = new BigDecimal("500");
    private static final double MIN_HIGH_DISCOUNT_PERCENT = 20.0;
    private static final double HIGH_DISCOUNT_PERCENT = 35.0;
    private static final BigDecimal MIN_DISCOUNT_IMPACT = new BigDecimal("200");
    private static final double MIN_DIGITAL_DROP_POINTS = 15.0;
    private static final double MAX_STOCKOUT_DAYS_COVER = 14.0;

    private final JdbcTemplate jdbc;
    private final BusinessContextAccessor context;
    private final PosCapabilityService capabilityService;
    private final CompanyRepository companyRepository;

    private BranchScopeGuard branchScopeGuard;
    private StockBalanceService stockBalanceService;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @Autowired(required = false)
    public void setStockBalanceService(StockBalanceService stockBalanceService) {
        this.stockBalanceService = stockBalanceService;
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
    public PosIntelligenceResponse getIntelligence(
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
        LocalDate resolvedFrom = from != null ? from : resolvedTo.minusDays(13);
        validateDateWindow(resolvedFrom, resolvedTo);

        long windowDays = Math.max(1L, ChronoUnit.DAYS.between(resolvedFrom, resolvedTo) + 1);
        LocalDate previousTo = resolvedFrom.minusDays(1);
        LocalDate previousFrom = previousTo.minusDays(windowDays - 1);

        int boundedLimit = Math.max(1, Math.min(limit, MAX_LIMIT));
        Long branchId = resolveBranchFilter(branchScopeGuard, requestedBranchId, companyWide);
        boolean isCompanyWide = branchId == null;

        String businessType = resolveBusinessType(companyRepository, tenantId, companyId);
        AuthorizedSections sections = resolveAuthorizedSections(context, capabilityService, businessType);

        List<String> availableCurrencies = sections.transactions()
                ? discoverCurrencies(tenantId, companyId, branchId, previousFrom, resolvedTo)
                : List.of(DEFAULT_CURRENCY);
        String chartCurrency = resolveChartCurrency(currency, availableCurrencies);

        SalesForecastSummary forecast = sections.transactions()
                ? loadForecast(tenantId, companyId, branchId, previousFrom, resolvedFrom, resolvedTo, windowDays, chartCurrency)
                : SalesForecastSummary.unauthorized(windowDays);

        List<BranchPosVelocityRow> branchVelocities = sections.transactions()
                ? loadBranchVelocities(tenantId, companyId, branchId, resolvedFrom, resolvedTo, windowDays, chartCurrency)
                : List.of();

        List<ShrinkageRiskAlert> shrinkageAlerts = (sections.transactions() || sections.sessions())
                ? loadShrinkageAlerts(tenantId, companyId, branchId, previousFrom, resolvedFrom, resolvedTo, chartCurrency, sections, boundedLimit)
                : List.of();

        List<StockoutRiskRow> stockoutRisks = (sections.transactions() && stockBalanceService != null)
                ? loadStockoutRisks(tenantId, companyId, branchId, resolvedFrom, resolvedTo, windowDays, chartCurrency, boundedLimit)
                : List.of();

        return new PosIntelligenceResponse(
                resolvedFrom,
                resolvedTo,
                previousFrom,
                previousTo,
                branchId,
                isCompanyWide,
                businessType,
                chartCurrency,
                availableCurrencies,
                sections,
                forecast,
                branchVelocities,
                shrinkageAlerts,
                stockoutRisks
        );
    }

    private List<String> discoverCurrencies(
            Long tenantId, Long companyId, Long branchId, LocalDate from, LocalDate to
    ) {
        ScopeFilter s = scopeWhere("pt", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(Date.valueOf(from));
        params.add(Date.valueOf(to));
        List<String> raw = jdbc.queryForList(
                "SELECT DISTINCT pt.currency FROM pos_transactions pt "
                        + "WHERE " + s.clause()
                        + " AND pt.status IN ('COMPLETED', 'CREDIT_NOTE', 'VOIDED') "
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

    private SalesForecastSummary loadForecast(
            Long tenantId, Long companyId, Long branchId,
            LocalDate previousFrom, LocalDate from, LocalDate to,
            long windowDays, String chartCurrency
    ) {
        ScopeFilter s = scopeWhere("pt", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(chartCurrency);
        params.add(Date.valueOf(previousFrom));
        params.add(Date.valueOf(to));

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT pt.transaction_date, pt.status, COUNT(*) AS tx_count, "
                        + "COALESCE(SUM(pt.total_amount), 0) AS amt "
                        + "FROM pos_transactions pt WHERE " + s.clause()
                        + " AND pt.status IN ('COMPLETED', 'CREDIT_NOTE') "
                        + "AND pt.currency = ? AND pt.transaction_date BETWEEN ? AND ? "
                        + "GROUP BY pt.transaction_date, pt.status",
                params.toArray());

        BigDecimal currNet = scaleMoney(BigDecimal.ZERO);
        BigDecimal prevNet = scaleMoney(BigDecimal.ZERO);

        long[] dowBills = new long[8];
        BigDecimal[] dowSales = new BigDecimal[8];
        int[] dowDayCounts = new int[8];
        for (int d = 1; d <= 7; d++) {
            dowSales[d] = scaleMoney(BigDecimal.ZERO);
        }

        LocalDate cursor = from;
        while (!cursor.isAfter(to)) {
            dowDayCounts[cursor.getDayOfWeek().getValue()]++;
            cursor = cursor.plusDays(1);
        }

        for (Map<String, Object> r : rows) {
            LocalDate txDate = toLocalDate(r.get("transaction_date"));
            if (txDate == null) continue;
            String status = str(r.get("status"));
            long cnt = toLongPrimitive(r.get("tx_count"));
            BigDecimal amt = toMoney(r.get("amt"));
            BigDecimal signed = "CREDIT_NOTE".equals(status) ? amt.abs().negate() : amt;

            if (txDate.isBefore(from)) {
                prevNet = prevNet.add(signed);
            } else {
                currNet = currNet.add(signed);
                int dow = txDate.getDayOfWeek().getValue();
                dowSales[dow] = dowSales[dow].add(signed);
                if ("COMPLETED".equals(status)) {
                    dowBills[dow] += cnt;
                }
            }
        }

        BigDecimal days = BigDecimal.valueOf(windowDays);
        BigDecimal currDaily = currNet.divide(days, MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal prevDaily = prevNet.divide(days, MONEY_SCALE, RoundingMode.HALF_UP);
        Double runRateDelta = prevDaily.compareTo(BigDecimal.ZERO) > 0
                ? currDaily.subtract(prevDaily)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(prevDaily, 1, RoundingMode.HALF_UP)
                        .doubleValue()
                : null;

        BigDecimal proj7 = scaleMoney(currDaily.multiply(BigDecimal.valueOf(7)));
        BigDecimal proj30 = scaleMoney(currDaily.multiply(BigDecimal.valueOf(30)));

        List<DayOfWeekSalesRow> dowRows = new ArrayList<>(7);
        for (int d = 1; d <= 7; d++) {
            int occurrences = Math.max(1, dowDayCounts[d]);
            BigDecimal avgDay = dowSales[d].divide(BigDecimal.valueOf(occurrences), MONEY_SCALE, RoundingMode.HALF_UP);
            double index = currDaily.compareTo(BigDecimal.ZERO) > 0
                    ? avgDay.divide(currDaily, 2, RoundingMode.HALF_UP).doubleValue()
                    : 0.0;
            String label = DayOfWeek.of(d).getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
            dowRows.add(new DayOfWeekSalesRow(
                    d, label, dowBills[d], scaleMoney(dowSales[d]), avgDay, index));
        }

        return new SalesForecastSummary(
                true, windowDays, scaleMoney(currNet), scaleMoney(prevNet),
                currDaily, prevDaily, runRateDelta, proj7, proj30, dowRows
        );
    }

    private List<BranchPosVelocityRow> loadBranchVelocities(
            Long tenantId, Long companyId, Long branchId,
            LocalDate from, LocalDate to, long windowDays, String chartCurrency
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

        Map<Long, BranchAcc> map = new LinkedHashMap<>();
        for (Map<String, Object> r : rows) {
            Long bid = toLong(r.get("branch_id"));
            BranchAcc acc = map.computeIfAbsent(bid, BranchAcc::new);
            String st = str(r.get("status"));
            long cnt = toLongPrimitive(r.get("cnt"));
            BigDecimal amt = toMoney(r.get("amt"));
            switch (st) {
                case "COMPLETED" -> {
                    acc.completed += cnt;
                    acc.netSales = acc.netSales.add(amt);
                }
                case "CREDIT_NOTE" -> {
                    acc.exceptions += cnt;
                    acc.netSales = acc.netSales.subtract(amt.abs());
                }
                case "VOIDED" -> acc.exceptions += cnt;
                default -> {
                }
            }
        }

        List<Map<String, Object>> cbmsRows = jdbc.queryForList(
                "SELECT pt.branch_id, COUNT(*) AS cnt FROM pos_transactions pt WHERE " + s.clause()
                        + " AND pt.cbms_synced = FALSE AND pt.status IN ('COMPLETED', 'CREDIT_NOTE') "
                        + "GROUP BY pt.branch_id",
                s.params().toArray());
        for (Map<String, Object> r : cbmsRows) {
            Long bid = toLong(r.get("branch_id"));
            BranchAcc acc = map.get(bid);
            if (acc != null) {
                acc.cbmsPending = toLongPrimitive(r.get("cnt"));
            }
        }

        BigDecimal days = BigDecimal.valueOf(windowDays);
        return map.values().stream()
                .map(b -> {
                    BigDecimal net = scaleMoney(b.netSales);
                    BigDecimal daily = net.divide(days, MONEY_SCALE, RoundingMode.HALF_UP);
                    BigDecimal proj30 = scaleMoney(daily.multiply(BigDecimal.valueOf(30)));
                    return new BranchPosVelocityRow(
                            b.branchId,
                            b.completed,
                            net,
                            daily,
                            proj30,
                            ratePercent(b.exceptions, b.completed + b.exceptions),
                            b.cbmsPending
                    );
                })
                .sorted(Comparator.comparing(BranchPosVelocityRow::netSales, Comparator.reverseOrder()))
                .toList();
    }

    private List<ShrinkageRiskAlert> loadShrinkageAlerts(
            Long tenantId, Long companyId, Long branchId,
            LocalDate previousFrom, LocalDate from, LocalDate to,
            String chartCurrency, AuthorizedSections sections, int limit
    ) {
        List<ShrinkageRiskAlert> alerts = new ArrayList<>();

        if (sections.transactions()) {
            ScopeFilter s = scopeWhere("pt", tenantId, companyId, branchId);
            List<Object> params = new ArrayList<>(s.params());
            params.add(chartCurrency);
            params.add(Date.valueOf(previousFrom));
            params.add(Date.valueOf(to));

            List<Map<String, Object>> txs = jdbc.queryForList(
                    "SELECT pt.id, pt.transaction_number, pt.transaction_date, pt.completed_at, "
                            + "pt.status, pt.cashier_id, pt.cashier_name, pt.payment_method, "
                            + "pt.subtotal_amount, pt.discount_amount, pt.total_amount, "
                            + "pt.split_cash_amount, pt.split_digital_amount "
                            + "FROM pos_transactions pt WHERE " + s.clause()
                            + " AND pt.status IN ('COMPLETED', 'CREDIT_NOTE', 'VOIDED') "
                            + "AND pt.currency = ? AND pt.transaction_date BETWEEN ? AND ? "
                            + "ORDER BY pt.transaction_date DESC, pt.id DESC",
                    params.toArray());

            Map<String, CashierStat> cashierStats = new HashMap<>();
            BigDecimal prevCompleted = BigDecimal.ZERO;
            BigDecimal prevDigitalCard = BigDecimal.ZERO;
            BigDecimal currCompleted = BigDecimal.ZERO;
            BigDecimal currDigitalCard = BigDecimal.ZERO;
            long offHoursCount = 0;
            BigDecimal offHoursAmt = BigDecimal.ZERO;
            LocalDate latestOffHoursDate = null;

            ZoneId zone = ZoneId.systemDefault();

            for (Map<String, Object> tx : txs) {
                LocalDate txDate = toLocalDate(tx.get("transaction_date"));
                if (txDate == null) continue;
                String status = str(tx.get("status"));
                BigDecimal total = toMoney(tx.get("total_amount"));
                BigDecimal sub = toMoney(tx.get("subtotal_amount"));
                BigDecimal disc = toMoney(tx.get("discount_amount"));

                if (txDate.isBefore(from)) {
                    if ("COMPLETED".equals(status)) {
                        prevCompleted = prevCompleted.add(total);
                        prevDigitalCard = prevDigitalCard.add(digitalCardPortion(tx, total));
                    }
                    continue;
                }

                String cid = str(tx.get("cashier_id"));
                String cname = str(tx.get("cashier_name"));
                CashierStat cs = cashierStats.computeIfAbsent(cid, id -> new CashierStat(id, cname));

                if ("COMPLETED".equals(status)) {
                    cs.completed++;
                    currCompleted = currCompleted.add(total);
                    currDigitalCard = currDigitalCard.add(digitalCardPortion(tx, total));

                    if (sub.compareTo(BigDecimal.ZERO) > 0 && disc.compareTo(MIN_DISCOUNT_IMPACT) >= 0) {
                        double discPct = sharePercent(disc, sub);
                        if (discPct >= MIN_HIGH_DISCOUNT_PERCENT) {
                            alerts.add(new ShrinkageRiskAlert(
                                    "EXCESSIVE_DISCOUNT",
                                    discPct >= HIGH_DISCOUNT_PERCENT ? "HIGH" : "MEDIUM",
                                    "High Discount Bill (" + discPct + "%)",
                                    cname + " applied " + discPct + "% discount on " + str(tx.get("transaction_number")),
                                    toLong(tx.get("id")),
                                    str(tx.get("transaction_number")),
                                    txDate,
                                    disc
                            ));
                        }
                    }

                    Instant compAt = toInstant(tx.get("completed_at"));
                    if (compAt != null) {
                        int hour = compAt.atZone(zone).getHour();
                        if (hour < 6) {
                            offHoursCount++;
                            offHoursAmt = offHoursAmt.add(total);
                            if (latestOffHoursDate == null) latestOffHoursDate = txDate;
                        }
                    }
                } else {
                    cs.voidOrReturn++;
                    cs.voidOrReturnAmt = cs.voidOrReturnAmt.add(total.abs());
                }
            }

            for (CashierStat cs : cashierStats.values()) {
                long denom = cs.completed + cs.voidOrReturn;
                if (cs.voidOrReturn >= 2 && denom > 0) {
                    double rate = ratePercent(cs.voidOrReturn, denom);
                    if (rate >= MIN_CASHIER_VOID_PERCENT) {
                        alerts.add(new ShrinkageRiskAlert(
                                "CASHIER_HIGH_VOID",
                                rate >= HIGH_CASHIER_VOID_PERCENT ? "HIGH" : "MEDIUM",
                                "Elevated Cashier Void/Return (" + rate + "%)",
                                (cs.name.isBlank() ? cs.id : cs.name) + " recorded " + cs.voidOrReturn
                                        + " voids/returns out of " + denom + " bills.",
                                null,
                                cs.name,
                                to,
                                scaleMoney(cs.voidOrReturnAmt)
                        ));
                    }
                }
            }

            if (offHoursCount >= 2) {
                alerts.add(new ShrinkageRiskAlert(
                        "OFF_HOURS_ACTIVITY",
                        "MEDIUM",
                        "Off-Hours POS Activity (" + offHoursCount + " bills)",
                        offHoursCount + " bills were finalized between midnight and 06:00.",
                        null,
                        null,
                        latestOffHoursDate != null ? latestOffHoursDate : to,
                        scaleMoney(offHoursAmt)
                ));
            }

            if (prevCompleted.compareTo(BigDecimal.ZERO) > 0 && currCompleted.compareTo(BigDecimal.ZERO) > 0) {
                double prevShare = sharePercent(prevDigitalCard, prevCompleted);
                double currShare = sharePercent(currDigitalCard, currCompleted);
                double drop = round1(prevShare - currShare);
                if (drop >= MIN_DIGITAL_DROP_POINTS) {
                    alerts.add(new ShrinkageRiskAlert(
                            "DIGITAL_SHARE_DROP",
                            drop >= 25.0 ? "HIGH" : "MEDIUM",
                            "Digital / Card Tender Drop (-" + drop + " pts)",
                            "Digital & card share fell from " + prevShare + "% to " + currShare + "% vs prior period.",
                            null,
                            null,
                            to,
                            scaleMoney(currCompleted)
                    ));
                }
            }
        }

        if (sections.sessions()) {
            ScopeFilter ss = scopeWhere("ps", tenantId, companyId, branchId);
            List<Object> sp = new ArrayList<>(ss.params());
            sp.add(Timestamp.from(from.atStartOfDay().toInstant(ZoneOffset.UTC)));
            sp.add(Timestamp.from(to.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)));
            sp.add(MIN_CASH_VARIANCE);

            List<Map<String, Object>> varRows = jdbc.queryForList(
                    "SELECT ps.id, ps.session_number, ps.register_name, ps.cashier_name, "
                            + "ps.closed_at, ps.cash_variance "
                            + "FROM pos_sessions ps WHERE " + ss.clause()
                            + " AND ps.status = 'CLOSED' AND ps.closed_at >= ? AND ps.closed_at < ? "
                            + "AND ps.cash_variance IS NOT NULL AND ABS(ps.cash_variance) >= ? "
                            + "ORDER BY ABS(ps.cash_variance) DESC",
                    sp.toArray());

            for (Map<String, Object> r : varRows) {
                BigDecimal var = toMoney(r.get("cash_variance"));
                BigDecimal absVar = var.abs();
                Instant closedAt = toInstant(r.get("closed_at"));
                LocalDate closedDate = closedAt != null
                        ? closedAt.atZone(ZoneId.systemDefault()).toLocalDate()
                        : to;
                String dir = var.signum() < 0 ? "Short" : "Over";
                alerts.add(new ShrinkageRiskAlert(
                        "CASH_DRAWER_VARIANCE",
                        absVar.compareTo(HIGH_CASH_VARIANCE) >= 0 ? "HIGH" : "MEDIUM",
                        "Drawer " + dir + " (" + str(r.get("register_name")) + ")",
                        str(r.get("cashier_name")) + " closed shift " + str(r.get("session_number"))
                                + " with cash variance of " + var.stripTrailingZeros().toPlainString(),
                        toLong(r.get("id")),
                        str(r.get("session_number")),
                        closedDate,
                        absVar
                ));
            }
        }

        alerts.sort(Comparator
                .comparing((ShrinkageRiskAlert a) -> "HIGH".equals(a.severity()) ? 0 : 1)
                .thenComparing(ShrinkageRiskAlert::impactAmount, Comparator.reverseOrder()));
        return alerts.size() > limit ? alerts.subList(0, limit) : alerts;
    }

    private static BigDecimal digitalCardPortion(Map<String, Object> tx, BigDecimal total) {
        String method = str(tx.get("payment_method")).trim().toUpperCase(Locale.ROOT);
        if ("CARD".equals(method) || "DIGITAL_WALLET".equals(method) || "BANK_TRANSFER".equals(method)) {
            return total;
        }
        if ("SPLIT".equals(method)) {
            return toMoney(tx.get("split_digital_amount"));
        }
        return BigDecimal.ZERO;
    }

    private List<StockoutRiskRow> loadStockoutRisks(
            Long tenantId, Long companyId, Long branchId,
            LocalDate from, LocalDate to, long windowDays, String chartCurrency, int limit
    ) {
        ScopeFilter s = scopeWhere("pt", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(chartCurrency);
        params.add(Date.valueOf(from));
        params.add(Date.valueOf(to));

        List<Map<String, Object>> salesRows = jdbc.queryForList(
                "SELECT pt.warehouse_id, MAX(pt.warehouse_name) AS warehouse_name, "
                        + "ptl.item_id, MAX(ptl.item_code) AS item_code, MAX(ptl.item_name) AS item_name, "
                        + "MAX(ptl.uom_code) AS uom_code, COALESCE(SUM(ptl.quantity), 0) AS qty_sold "
                        + "FROM pos_transaction_lines ptl "
                        + "JOIN pos_transactions pt ON pt.id = ptl.pos_transaction_id "
                        + "AND pt.tenant_id = ptl.tenant_id AND pt.company_id = ptl.company_id "
                        + "WHERE " + s.clause()
                        + " AND pt.status = 'COMPLETED' AND pt.currency = ? "
                        + "AND pt.transaction_date BETWEEN ? AND ? "
                        + "GROUP BY pt.warehouse_id, ptl.item_id "
                        + "HAVING COALESCE(SUM(ptl.quantity), 0) > 0",
                params.toArray());

        if (salesRows.isEmpty()) {
            return List.of();
        }

        Map<Long, Map<Long, StockBalanceService.StockBalanceResponse>> stockByWarehouse = new HashMap<>();
        for (Map<String, Object> r : salesRows) {
            Long whId = toLong(r.get("warehouse_id"));
            if (whId != null && !stockByWarehouse.containsKey(whId)) {
                Map<Long, StockBalanceService.StockBalanceResponse> byItem = new HashMap<>();
                try {
                    for (StockBalanceService.StockBalanceResponse sb : stockBalanceService.findByWarehouse(whId)) {
                        if (sb.getItemId() != null) {
                            byItem.put(sb.getItemId(), sb);
                        }
                    }
                } catch (RuntimeException ignored) {
                }
                stockByWarehouse.put(whId, byItem);
            }
        }

        BigDecimal days = BigDecimal.valueOf(windowDays);
        List<StockoutRiskRow> risks = new ArrayList<>();

        for (Map<String, Object> r : salesRows) {
            Long whId = toLong(r.get("warehouse_id"));
            Long itemId = toLong(r.get("item_id"));
            if (whId == null || itemId == null) continue;

            StockBalanceService.StockBalanceResponse sb = stockByWarehouse
                    .getOrDefault(whId, Map.of())
                    .get(itemId);
            if (sb == null) {
                continue;
            }

            BigDecimal soldQty = toMoney(r.get("qty_sold")).setScale(3, RoundingMode.HALF_UP);
            BigDecimal dailyVelocity = soldQty.divide(days, 3, RoundingMode.HALF_UP);
            if (dailyVelocity.compareTo(BigDecimal.ZERO) <= 0) continue;

            BigDecimal available = sb.getAvailableQuantity() != null
                    ? sb.getAvailableQuantity().setScale(3, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP);
            BigDecimal reorderLvl = sb.getReorderLevel() != null
                    ? sb.getReorderLevel().setScale(3, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP);

            double coverDays = available.compareTo(BigDecimal.ZERO) <= 0
                    ? 0.0
                    : round1(available.divide(dailyVelocity, 2, RoundingMode.HALF_UP).doubleValue());

            boolean belowReorder = reorderLvl.compareTo(BigDecimal.ZERO) > 0 && available.compareTo(reorderLvl) <= 0;
            if (coverDays > MAX_STOCKOUT_DAYS_COVER && !belowReorder) {
                continue;
            }

            String severity = coverDays <= 3.0 ? "CRITICAL" : (coverDays <= 7.0 ? "HIGH" : "MEDIUM");
            risks.add(new StockoutRiskRow(
                    itemId,
                    str(r.get("item_code")),
                    str(r.get("item_name")),
                    str(r.get("uom_code")),
                    whId,
                    str(r.get("warehouse_name")),
                    soldQty,
                    dailyVelocity,
                    available,
                    reorderLvl,
                    coverDays,
                    severity
            ));
        }

        risks.sort(Comparator.comparing(StockoutRiskRow::daysOfCover, Comparator.nullsLast(Comparator.naturalOrder())));
        return risks.size() > limit ? risks.subList(0, limit) : risks;
    }

    private static final class BranchAcc {
        final Long branchId;
        long completed;
        long exceptions;
        long cbmsPending;
        BigDecimal netSales = scaleMoney(BigDecimal.ZERO);

        BranchAcc(Long branchId) {
            this.branchId = branchId;
        }
    }

    private static final class CashierStat {
        final String id;
        final String name;
        long completed;
        long voidOrReturn;
        BigDecimal voidOrReturnAmt = BigDecimal.ZERO;

        CashierStat(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }
}
