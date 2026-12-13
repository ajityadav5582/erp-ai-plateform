package com.erp.business.pos.analytics;

import com.erp.business.pos.analytics.dto.PosAnalyticsDto.AuthorizedSections;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.CashVarianceException;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.CbmsPendingException;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.HourlyPeakBucket;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.PaymentMethodBreakdownRow;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.PosAnalyticsGranularity;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.PosExceptionsResponse;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.PosKpiSummary;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.PosTrendAnalyticsResponse;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.SalesTrendBucket;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.StaleSessionException;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.TrendMetric;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.VoidReturnException;
import com.erp.business.pos.capability.PosCapabilityService;
import com.erp.business.pos.shared.security.PosRegisterPermissions;
import com.erp.business.pos.shared.security.PosSessionPermissions;
import com.erp.business.pos.shared.security.PosTransactionPermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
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
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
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

import static com.erp.business.pos.analytics.PosAnalyticsSupport.*;

/**
 * Phase 1 POS analytics service: computes branch-isolated net/gross sales KPIs,
 * period-over-period trends (DAY / WEEK / BS_MONTH / AD_MONTH), intraday peak hours,
 * payment tender mix, and live CBMS / drawer variance / stale session exceptions.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PosAnalyticsServiceImpl implements PosAnalyticsService {

    private static final int MAX_EXCEPTION_LIMIT = 50;
    private static final long STALE_SESSION_HOURS = 14L;

    private static final DateTimeFormatter DAY_LABEL = DateTimeFormatter.ofPattern("MMM dd", Locale.ENGLISH);
    private static final DateTimeFormatter AD_MONTH_LABEL = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);
    private static final String[] BS_MONTH_NAMES = {
            "", "Baisakh", "Jestha", "Ashadh", "Shrawan", "Bhadra", "Ashwin",
            "Kartik", "Mangsir", "Poush", "Magh", "Falgun", "Chaitra"
    };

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
    public PosTrendAnalyticsResponse getTrendAnalytics(
            Long tenantId,
            Long companyId,
            LocalDate from,
            LocalDate to,
            PosAnalyticsGranularity granularity,
            Long requestedBranchId,
            boolean companyWide,
            String currency
    ) {
        requireTenantCompany(tenantId, companyId);

        LocalDate today = LocalDate.now();
        LocalDate resolvedTo = to != null ? to : today;
        LocalDate resolvedFrom = from != null ? from : resolvedTo.minusDays(6);
        validateDateWindow(resolvedFrom, resolvedTo);

        PosAnalyticsGranularity resolvedGranularity = granularity != null ? granularity : PosAnalyticsGranularity.DAY;
        Long branchId = resolveBranchFilter(branchScopeGuard, requestedBranchId, companyWide);
        boolean isCompanyWide = branchId == null;

        long spanDays = Math.max(1L, ChronoUnit.DAYS.between(resolvedFrom, resolvedTo) + 1);
        LocalDate previousTo = resolvedFrom.minusDays(1);
        LocalDate previousFrom = previousTo.minusDays(spanDays - 1);

        String businessType = resolveBusinessType(companyRepository, tenantId, companyId);
        AuthorizedSections sections = resolveAuthorizedSections(context, capabilityService, businessType);

        List<String> availableCurrencies = sections.transactions()
                ? discoverCurrencies(tenantId, companyId, branchId, previousFrom, resolvedTo)
                : List.of(DEFAULT_CURRENCY);
        String chartCurrency = resolveChartCurrency(currency, availableCurrencies);

        PosKpiSummary kpis = loadKpis(
                tenantId, companyId, branchId, previousFrom, resolvedFrom, resolvedTo, chartCurrency, sections);

        List<SalesTrendBucket> salesTrendSeries = sections.transactions()
                ? loadSalesTrendSeries(tenantId, companyId, branchId, resolvedFrom, resolvedTo, resolvedGranularity, chartCurrency)
                : List.of();

        List<HourlyPeakBucket> hourlyPeakSeries = sections.transactions()
                ? loadHourlyPeakSeries(tenantId, companyId, branchId, resolvedFrom, resolvedTo, chartCurrency)
                : List.of();

        List<PaymentMethodBreakdownRow> paymentMix = sections.transactions()
                ? loadPaymentMix(tenantId, companyId, branchId, resolvedFrom, resolvedTo, chartCurrency)
                : List.of();

        return new PosTrendAnalyticsResponse(
                resolvedFrom,
                resolvedTo,
                previousFrom,
                previousTo,
                resolvedGranularity,
                branchId,
                isCompanyWide,
                businessType,
                chartCurrency,
                availableCurrencies,
                sections,
                kpis,
                salesTrendSeries,
                hourlyPeakSeries,
                paymentMix
        );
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
    public PosExceptionsResponse getExceptions(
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

        String businessType = resolveBusinessType(companyRepository, tenantId, companyId);
        AuthorizedSections sections = resolveAuthorizedSections(context, capabilityService, businessType);

        List<CbmsPendingException> cbmsPending = sections.transactions()
                ? loadCbmsPending(tenantId, companyId, branchId, boundedLimit)
                : List.of();

        List<CashVarianceException> cashVariances = sections.sessions()
                ? loadCashVariances(tenantId, companyId, branchId, boundedLimit)
                : List.of();

        List<StaleSessionException> staleSessions = sections.sessions()
                ? loadStaleSessions(tenantId, companyId, branchId, boundedLimit)
                : List.of();

        List<VoidReturnException> recentVoidsAndReturns = sections.transactions()
                ? loadRecentVoidsAndReturns(tenantId, companyId, branchId, boundedLimit)
                : List.of();

        return new PosExceptionsResponse(
                branchId,
                isCompanyWide,
                businessType,
                sections,
                cbmsPending,
                cashVariances,
                staleSessions,
                recentVoidsAndReturns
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
                        + " AND pt.status IN ('COMPLETED', 'CREDIT_NOTE', 'VOIDED') "
                        + "AND pt.transaction_date BETWEEN ? AND ?",
                String.class,
                params.toArray());

        Set<String> normalized = new LinkedHashSet<>();
        for (String c : raw) {
            normalized.add(normalizeCurrency(c));
        }
        List<String> list = new ArrayList<>(normalized);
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

    private PosKpiSummary loadKpis(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate previousFrom,
            LocalDate from,
            LocalDate to,
            String chartCurrency,
            AuthorizedSections sections
    ) {
        if (!sections.transactions() && !sections.sessions()) {
            return PosKpiSummary.empty();
        }

        PeriodTotals curr = new PeriodTotals();
        PeriodTotals prev = new PeriodTotals();
        long cbmsPendingCount = 0L;

        if (sections.transactions()) {
            ScopeFilter s = scopeWhere("pt", tenantId, companyId, branchId);
            List<Object> params = new ArrayList<>(s.params());
            params.add(chartCurrency);
            params.add(Date.valueOf(previousFrom));
            params.add(Date.valueOf(to));

            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT pt.transaction_date, pt.status, "
                            + "COUNT(*) AS tx_count, "
                            + "COALESCE(SUM(pt.subtotal_amount), 0) AS subtotal_sum, "
                            + "COALESCE(SUM(pt.discount_amount), 0) AS discount_sum, "
                            + "COALESCE(SUM(pt.vat_amount), 0) AS vat_sum, "
                            + "COALESCE(SUM(pt.total_amount), 0) AS total_sum "
                            + "FROM pos_transactions pt "
                            + "WHERE " + s.clause()
                            + " AND pt.status IN ('COMPLETED', 'CREDIT_NOTE', 'VOIDED') "
                            + "AND pt.currency = ? AND pt.transaction_date BETWEEN ? AND ? "
                            + "GROUP BY pt.transaction_date, pt.status",
                    params.toArray());

            for (Map<String, Object> r : rows) {
                LocalDate txDate = toLocalDate(r.get("transaction_date"));
                if (txDate == null) continue;
                PeriodTotals target = txDate.isBefore(from) ? prev : curr;
                String status = str(r.get("status"));
                long count = toLongPrimitive(r.get("tx_count"));
                BigDecimal sub = toMoney(r.get("subtotal_sum"));
                BigDecimal disc = toMoney(r.get("discount_sum"));
                BigDecimal vat = toMoney(r.get("vat_sum"));
                BigDecimal tot = toMoney(r.get("total_sum"));
                switch (status) {
                    case "COMPLETED" -> {
                        target.completedBills += count;
                        target.completedSubtotal = target.completedSubtotal.add(sub);
                        target.completedDiscounts = target.completedDiscounts.add(disc);
                        target.completedVat = target.completedVat.add(vat);
                        target.grossSales = target.grossSales.add(tot);
                    }
                    case "CREDIT_NOTE" -> {
                        target.returnCount += count;
                        target.returnCreditAmount = target.returnCreditAmount.add(tot.abs());
                        target.returnVat = target.returnVat.add(vat.abs());
                    }
                    case "VOIDED" -> {
                        target.voidCount += count;
                        target.voidedAmount = target.voidedAmount.add(tot.abs());
                    }
                    default -> {
                    }
                }
            }

            List<Object> cbmsParams = new ArrayList<>(s.params());
            Map<String, Object> cbmsRow = jdbc.queryForMap(
                    "SELECT COUNT(*) AS cnt FROM pos_transactions pt "
                            + "WHERE " + s.clause()
                            + " AND pt.cbms_synced = FALSE AND pt.status IN ('COMPLETED', 'CREDIT_NOTE')",
                    cbmsParams.toArray());
            cbmsPendingCount = toLongPrimitive(cbmsRow.get("cnt"));
        }

        long activeSessionsCount = 0L;
        BigDecimal liveOpenSales = scaleMoney(BigDecimal.ZERO);
        if (sections.sessions()) {
            ScopeFilter ss = scopeWhere("ps", tenantId, companyId, branchId);
            Map<String, Object> liveRow = jdbc.queryForMap(
                    "SELECT COUNT(*) AS cnt, "
                            + "COALESCE(SUM(ps.total_cash_sales + ps.total_card_sales + ps.total_wallet_sales + ps.total_other_sales), 0) AS live_sales "
                            + "FROM pos_sessions ps WHERE " + ss.clause() + " AND ps.status = 'OPEN'",
                    ss.params().toArray());
            activeSessionsCount = toLongPrimitive(liveRow.get("cnt"));
            liveOpenSales = toMoney(liveRow.get("live_sales"));
        }

        BigDecimal currNet = scaleMoney(curr.grossSales.subtract(curr.returnCreditAmount));
        BigDecimal prevNet = scaleMoney(prev.grossSales.subtract(prev.returnCreditAmount));
        BigDecimal currAtv = curr.completedBills > 0
                ? curr.grossSales.divide(BigDecimal.valueOf(curr.completedBills), MONEY_SCALE, RoundingMode.HALF_UP)
                : scaleMoney(BigDecimal.ZERO);
        BigDecimal prevAtv = prev.completedBills > 0
                ? prev.grossSales.divide(BigDecimal.valueOf(prev.completedBills), MONEY_SCALE, RoundingMode.HALF_UP)
                : scaleMoney(BigDecimal.ZERO);
        BigDecimal currNetVat = scaleMoney(curr.completedVat.subtract(curr.returnVat));
        BigDecimal prevNetVat = scaleMoney(prev.completedVat.subtract(prev.returnVat));

        return new PosKpiSummary(
                buildTrend(currNet, prevNet),
                buildTrend(curr.grossSales, prev.grossSales),
                buildTrend(BigDecimal.valueOf(curr.completedBills), BigDecimal.valueOf(prev.completedBills)),
                buildTrend(currAtv, prevAtv),
                buildTrend(curr.completedDiscounts, prev.completedDiscounts),
                buildTrend(currNetVat, prevNetVat),
                buildTrend(curr.returnCreditAmount, prev.returnCreditAmount),
                buildTrend(curr.voidedAmount, prev.voidedAmount),
                activeSessionsCount,
                liveOpenSales,
                ratePercent(curr.voidCount, curr.completedBills + curr.voidCount),
                ratePercent(curr.returnCount, curr.completedBills + curr.returnCount),
                sharePercent(curr.completedDiscounts, curr.completedSubtotal),
                cbmsPendingCount
        );
    }

    private List<SalesTrendBucket> loadSalesTrendSeries(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate from,
            LocalDate to,
            PosAnalyticsGranularity granularity,
            String chartCurrency
    ) {
        Map<String, BucketAcc> buckets = initBuckets(from, to, granularity);

        ScopeFilter s = scopeWhere("pt", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(chartCurrency);
        params.add(Date.valueOf(from));
        params.add(Date.valueOf(to));

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT pt.transaction_date, pt.status, "
                        + "COUNT(*) AS tx_count, "
                        + "COALESCE(SUM(pt.discount_amount), 0) AS discount_sum, "
                        + "COALESCE(SUM(pt.vat_amount), 0) AS vat_sum, "
                        + "COALESCE(SUM(pt.total_amount), 0) AS total_sum "
                        + "FROM pos_transactions pt "
                        + "WHERE " + s.clause()
                        + " AND pt.status IN ('COMPLETED', 'CREDIT_NOTE') "
                        + "AND pt.currency = ? AND pt.transaction_date BETWEEN ? AND ? "
                        + "GROUP BY pt.transaction_date, pt.status",
                params.toArray());

        for (Map<String, Object> r : rows) {
            LocalDate date = toLocalDate(r.get("transaction_date"));
            if (date == null) continue;
            BucketKey bk = bucketKeyFor(date, granularity);
            BucketAcc acc = buckets.computeIfAbsent(bk.key(),
                    k -> new BucketAcc(bk.key(), bk.label(), bk.start(), bk.end()));

            String status = str(r.get("status"));
            long count = toLongPrimitive(r.get("tx_count"));
            BigDecimal disc = toMoney(r.get("discount_sum"));
            BigDecimal vat = toMoney(r.get("vat_sum"));
            BigDecimal tot = toMoney(r.get("total_sum"));
            if ("COMPLETED".equals(status)) {
                acc.grossSales = acc.grossSales.add(tot);
                acc.discountAmount = acc.discountAmount.add(disc);
                acc.vatAmount = acc.vatAmount.add(vat);
                acc.billCount += count;
            } else if ("CREDIT_NOTE".equals(status)) {
                acc.returnsAmount = acc.returnsAmount.add(tot.abs());
                acc.vatAmount = acc.vatAmount.subtract(vat.abs());
            }
        }

        return buckets.values().stream()
                .map(b -> {
                    BigDecimal net = scaleMoney(b.grossSales.subtract(b.returnsAmount));
                    BigDecimal atv = b.billCount > 0
                            ? b.grossSales.divide(BigDecimal.valueOf(b.billCount), MONEY_SCALE, RoundingMode.HALF_UP)
                            : scaleMoney(BigDecimal.ZERO);
                    return new SalesTrendBucket(
                            b.key,
                            b.label,
                            b.start,
                            b.end,
                            scaleMoney(b.grossSales),
                            net,
                            scaleMoney(b.returnsAmount),
                            scaleMoney(b.discountAmount),
                            scaleMoney(b.vatAmount),
                            b.billCount,
                            atv
                    );
                })
                .toList();
    }

    private List<HourlyPeakBucket> loadHourlyPeakSeries(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate from,
            LocalDate to,
            String chartCurrency
    ) {
        long[] counts = new long[24];
        BigDecimal[] totals = new BigDecimal[24];
        for (int h = 0; h < 24; h++) {
            totals[h] = scaleMoney(BigDecimal.ZERO);
        }

        ScopeFilter s = scopeWhere("pt", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(chartCurrency);
        params.add(Date.valueOf(from));
        params.add(Date.valueOf(to));

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT pt.completed_at, pt.status, pt.total_amount "
                        + "FROM pos_transactions pt "
                        + "WHERE " + s.clause()
                        + " AND pt.status IN ('COMPLETED', 'CREDIT_NOTE') "
                        + "AND pt.completed_at IS NOT NULL "
                        + "AND pt.currency = ? AND pt.transaction_date BETWEEN ? AND ?",
                params.toArray());

        ZoneId zone = ZoneId.systemDefault();
        for (Map<String, Object> r : rows) {
            Instant completedAt = toInstant(r.get("completed_at"));
            if (completedAt == null) continue;
            int hour = completedAt.atZone(zone).getHour();
            String status = str(r.get("status"));
            BigDecimal amt = toMoney(r.get("total_amount"));
            if ("COMPLETED".equals(status)) {
                counts[hour]++;
                totals[hour] = totals[hour].add(amt);
            } else if ("CREDIT_NOTE".equals(status)) {
                totals[hour] = totals[hour].subtract(amt.abs());
            }
        }

        List<HourlyPeakBucket> result = new ArrayList<>(24);
        for (int h = 0; h < 24; h++) {
            result.add(new HourlyPeakBucket(
                    h,
                    String.format(Locale.ROOT, "%02d:00", h),
                    counts[h],
                    scaleMoney(totals[h])
            ));
        }
        return result;
    }

    private List<PaymentMethodBreakdownRow> loadPaymentMix(
            Long tenantId,
            Long companyId,
            Long branchId,
            LocalDate from,
            LocalDate to,
            String chartCurrency
    ) {
        ScopeFilter s = scopeWhere("pt", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(chartCurrency);
        params.add(Date.valueOf(from));
        params.add(Date.valueOf(to));

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT COALESCE(pt.payment_method, 'OTHER') AS method, "
                        + "pt.total_amount, pt.split_cash_amount, pt.split_digital_amount "
                        + "FROM pos_transactions pt "
                        + "WHERE " + s.clause()
                        + " AND pt.status = 'COMPLETED' "
                        + "AND pt.currency = ? AND pt.transaction_date BETWEEN ? AND ?",
                params.toArray());

        Map<String, TenderAcc> tenders = new LinkedHashMap<>();
        BigDecimal grandTotal = BigDecimal.ZERO;

        for (Map<String, Object> r : rows) {
            String method = str(r.get("method")).trim().toUpperCase(Locale.ROOT);
            if (method.isEmpty()) method = "OTHER";
            BigDecimal total = toMoney(r.get("total_amount"));
            grandTotal = grandTotal.add(total);

            if ("SPLIT".equals(method)) {
                BigDecimal cashPart = toMoney(r.get("split_cash_amount"));
                BigDecimal digitalPart = toMoney(r.get("split_digital_amount"));
                BigDecimal splitAllocated = cashPart.add(digitalPart);
                if (splitAllocated.compareTo(BigDecimal.ZERO) > 0) {
                    boolean cashDominates = cashPart.compareTo(digitalPart) >= 0;
                    if (cashPart.compareTo(BigDecimal.ZERO) > 0) {
                        TenderAcc cashAcc = tenders.computeIfAbsent("CASH", TenderAcc::new);
                        cashAcc.amount = cashAcc.amount.add(cashPart);
                        if (cashDominates) cashAcc.billCount++;
                    }
                    if (digitalPart.compareTo(BigDecimal.ZERO) > 0) {
                        TenderAcc digAcc = tenders.computeIfAbsent("DIGITAL_WALLET", TenderAcc::new);
                        digAcc.amount = digAcc.amount.add(digitalPart);
                        if (!cashDominates) digAcc.billCount++;
                    }
                    BigDecimal rem = total.subtract(splitAllocated);
                    if (rem.abs().compareTo(new BigDecimal("0.01")) > 0) {
                        TenderAcc remAcc = tenders.computeIfAbsent("SPLIT", TenderAcc::new);
                        remAcc.amount = remAcc.amount.add(rem);
                    }
                    continue;
                }
            }

            TenderAcc acc = tenders.computeIfAbsent(method, TenderAcc::new);
            acc.billCount++;
            acc.amount = acc.amount.add(total);
        }

        final BigDecimal denom = scaleMoney(grandTotal);
        return tenders.values().stream()
                .map(t -> new PaymentMethodBreakdownRow(
                        t.method,
                        t.billCount,
                        scaleMoney(t.amount),
                        sharePercent(t.amount, denom)
                ))
                .sorted(Comparator.comparing(PaymentMethodBreakdownRow::amount, Comparator.reverseOrder()))
                .toList();
    }

    private List<CbmsPendingException> loadCbmsPending(
            Long tenantId,
            Long companyId,
            Long branchId,
            int limit
    ) {
        ScopeFilter s = scopeWhere("pt", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(limit);

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT pt.id, pt.transaction_number, pt.transaction_date, pt.completed_at, "
                        + "pt.total_amount, pt.cbms_retry_count, pt.cbms_response "
                        + "FROM pos_transactions pt "
                        + "WHERE " + s.clause()
                        + " AND pt.cbms_synced = FALSE AND pt.status IN ('COMPLETED', 'CREDIT_NOTE') "
                        + "ORDER BY pt.cbms_retry_count DESC, pt.transaction_date ASC, pt.id ASC LIMIT ?",
                params.toArray());

        return rows.stream()
                .map(r -> new CbmsPendingException(
                        toLong(r.get("id")),
                        str(r.get("transaction_number")),
                        toLocalDate(r.get("transaction_date")),
                        toInstant(r.get("completed_at")),
                        toMoney(r.get("total_amount")),
                        toInt(r.get("cbms_retry_count")),
                        r.get("cbms_response") != null ? r.get("cbms_response").toString() : null
                ))
                .toList();
    }

    private List<CashVarianceException> loadCashVariances(
            Long tenantId,
            Long companyId,
            Long branchId,
            int limit
    ) {
        ScopeFilter s = scopeWhere("ps", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(limit);

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT ps.id, ps.session_number, ps.register_name, ps.cashier_name, "
                        + "ps.closed_at, ps.expected_cash, ps.closing_cash_amount, ps.cash_variance "
                        + "FROM pos_sessions ps "
                        + "WHERE " + s.clause()
                        + " AND ps.status = 'CLOSED' AND ps.cash_variance IS NOT NULL AND ABS(ps.cash_variance) > 0 "
                        + "ORDER BY ps.closed_at DESC LIMIT ?",
                params.toArray());

        return rows.stream()
                .map(r -> new CashVarianceException(
                        toLong(r.get("id")),
                        str(r.get("session_number")),
                        str(r.get("register_name")),
                        str(r.get("cashier_name")),
                        toInstant(r.get("closed_at")),
                        toMoney(r.get("expected_cash")),
                        toMoney(r.get("closing_cash_amount")),
                        toMoney(r.get("cash_variance"))
                ))
                .toList();
    }

    private List<StaleSessionException> loadStaleSessions(
            Long tenantId,
            Long companyId,
            Long branchId,
            int limit
    ) {
        ScopeFilter s = scopeWhere("ps", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(limit);

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT ps.id, ps.session_number, ps.register_name, ps.cashier_name, ps.opened_at, "
                        + "(ps.total_cash_sales + ps.total_card_sales + ps.total_wallet_sales + ps.total_other_sales) AS gross_sales "
                        + "FROM pos_sessions ps "
                        + "WHERE " + s.clause()
                        + " AND ps.status = 'OPEN' ORDER BY ps.opened_at ASC LIMIT ?",
                params.toArray());

        Instant now = Instant.now();
        List<StaleSessionException> result = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Instant openedAt = toInstant(r.get("opened_at"));
            long hours = openedAt != null ? Math.max(0L, Duration.between(openedAt, now).toHours()) : 0L;
            if (hours >= STALE_SESSION_HOURS) {
                result.add(new StaleSessionException(
                        toLong(r.get("id")),
                        str(r.get("session_number")),
                        str(r.get("register_name")),
                        str(r.get("cashier_name")),
                        openedAt,
                        hours,
                        toMoney(r.get("gross_sales"))
                ));
            }
        }
        return result;
    }

    private List<VoidReturnException> loadRecentVoidsAndReturns(
            Long tenantId,
            Long companyId,
            Long branchId,
            int limit
    ) {
        ScopeFilter s = scopeWhere("pt", tenantId, companyId, branchId);
        List<Object> params = new ArrayList<>(s.params());
        params.add(limit);

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT pt.id, pt.transaction_number, pt.status, pt.transaction_date, "
                        + "pt.cashier_name, pt.void_reason, pt.total_amount "
                        + "FROM pos_transactions pt "
                        + "WHERE " + s.clause()
                        + " AND pt.status IN ('VOIDED', 'CREDIT_NOTE') "
                        + "ORDER BY pt.transaction_date DESC, pt.id DESC LIMIT ?",
                params.toArray());

        return rows.stream()
                .map(r -> new VoidReturnException(
                        toLong(r.get("id")),
                        str(r.get("transaction_number")),
                        str(r.get("status")),
                        toLocalDate(r.get("transaction_date")),
                        str(r.get("cashier_name")),
                        r.get("void_reason") != null ? r.get("void_reason").toString() : null,
                        toMoney(r.get("total_amount"))
                ))
                .toList();
    }

    private static TrendMetric buildTrend(BigDecimal curr, BigDecimal prev) {
        BigDecimal c = scaleMoney(curr);
        BigDecimal p = scaleMoney(prev);
        Double delta = null;
        if (p.compareTo(BigDecimal.ZERO) > 0) {
            delta = c.subtract(p)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(p, 1, RoundingMode.HALF_UP)
                    .doubleValue();
        }
        return new TrendMetric(c, p, delta);
    }

    private Map<String, BucketAcc> initBuckets(LocalDate from, LocalDate to, PosAnalyticsGranularity granularity) {
        Map<String, BucketAcc> map = new LinkedHashMap<>();
        LocalDate cursor = from;
        while (!cursor.isAfter(to)) {
            BucketKey bk = bucketKeyFor(cursor, granularity);
            map.computeIfAbsent(bk.key(), k -> new BucketAcc(bk.key(), bk.label(), bk.start(), bk.end()));
            cursor = switch (granularity) {
                case DAY -> cursor.plusDays(1);
                case WEEK -> bk.end().plusDays(1);
                case AD_MONTH -> cursor.plusMonths(1).withDayOfMonth(1);
                case BS_MONTH -> {
                    LocalDate next = bk.end().plusDays(1);
                    yield next.isAfter(cursor) ? next : cursor.plusDays(1);
                }
            };
        }
        return map;
    }

    private BucketKey bucketKeyFor(LocalDate date, PosAnalyticsGranularity granularity) {
        return switch (granularity) {
            case DAY -> new BucketKey(date.toString(), DAY_LABEL.format(date), date, date);
            case WEEK -> {
                LocalDate start = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                LocalDate end = start.plusDays(6);
                yield new BucketKey("W:" + start, DAY_LABEL.format(start), start, end);
            }
            case AD_MONTH -> {
                YearMonth ym = YearMonth.from(date);
                yield new BucketKey(ym.toString(), AD_MONTH_LABEL.format(ym.atDay(1)), ym.atDay(1), ym.atEndOfMonth());
            }
            case BS_MONTH -> {
                try {
                    NepaliDate bs = NepaliDateConverter.fromAd(date);
                    String monthName = bs.month() >= 1 && bs.month() <= 12
                            ? BS_MONTH_NAMES[bs.month()] : "M" + bs.month();
                    String key = String.format(Locale.ROOT, "%04d-%02d", bs.year(), bs.month());
                    String label = monthName + " " + bs.year();
                    LocalDate start = NepaliDateConverter.toAd(bs.year(), bs.month(), 1);
                    int nextYear = bs.month() == 12 ? bs.year() + 1 : bs.year();
                    int nextMonth = bs.month() == 12 ? 1 : bs.month() + 1;
                    LocalDate end = NepaliDateConverter.toAd(nextYear, nextMonth, 1).minusDays(1);
                    yield new BucketKey(key, label, start, end);
                } catch (RuntimeException ex) {
                    YearMonth ym = YearMonth.from(date);
                    yield new BucketKey(ym.toString(), AD_MONTH_LABEL.format(ym.atDay(1)), ym.atDay(1), ym.atEndOfMonth());
                }
            }
        };
    }

    private static final class PeriodTotals {
        long completedBills;
        long returnCount;
        long voidCount;
        BigDecimal completedSubtotal = scaleMoney(BigDecimal.ZERO);
        BigDecimal completedDiscounts = scaleMoney(BigDecimal.ZERO);
        BigDecimal completedVat = scaleMoney(BigDecimal.ZERO);
        BigDecimal grossSales = scaleMoney(BigDecimal.ZERO);
        BigDecimal returnCreditAmount = scaleMoney(BigDecimal.ZERO);
        BigDecimal returnVat = scaleMoney(BigDecimal.ZERO);
        BigDecimal voidedAmount = scaleMoney(BigDecimal.ZERO);
    }

    private static final class BucketAcc {
        final String key;
        final String label;
        final LocalDate start;
        final LocalDate end;
        BigDecimal grossSales = scaleMoney(BigDecimal.ZERO);
        BigDecimal returnsAmount = scaleMoney(BigDecimal.ZERO);
        BigDecimal discountAmount = scaleMoney(BigDecimal.ZERO);
        BigDecimal vatAmount = scaleMoney(BigDecimal.ZERO);
        long billCount;

        BucketAcc(String key, String label, LocalDate start, LocalDate end) {
            this.key = key;
            this.label = label;
            this.start = start;
            this.end = end;
        }
    }

    private static final class TenderAcc {
        final String method;
        long billCount;
        BigDecimal amount = scaleMoney(BigDecimal.ZERO);

        TenderAcc(String method) {
            this.method = method;
        }
    }

    private record BucketKey(String key, String label, LocalDate start, LocalDate end) {
    }
}
