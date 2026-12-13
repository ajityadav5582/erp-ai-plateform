package com.erp.business.pos.analytics.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Phase 1 POS analytics and operational exception response contracts.
 */
public final class PosAnalyticsDto {

    private PosAnalyticsDto() {
    }

    public enum PosAnalyticsGranularity {
        DAY,
        WEEK,
        BS_MONTH,
        AD_MONTH
    }

    public record AuthorizedSections(
            boolean transactions,
            boolean sessions,
            boolean registers,
            boolean hospitality
    ) {
    }

    public record TrendMetric(
            BigDecimal currentValue,
            BigDecimal previousValue,
            Double deltaPercent
    ) {
        public static TrendMetric empty() {
            return new TrendMetric(BigDecimal.ZERO, BigDecimal.ZERO, null);
        }
    }

    public record PosKpiSummary(
            TrendMetric netSales,
            TrendMetric grossSales,
            TrendMetric completedBills,
            TrendMetric averageTicketValue,
            TrendMetric discountAmount,
            TrendMetric vatCollected,
            TrendMetric returnCreditAmount,
            TrendMetric voidedAmount,
            long activeOpenSessionsCount,
            BigDecimal liveOpenSessionsGrossSales,
            double voidRatePercent,
            double returnRatePercent,
            double discountRatePercent,
            long cbmsPendingCount
    ) {
        public static PosKpiSummary empty() {
            return new PosKpiSummary(
                    TrendMetric.empty(),
                    TrendMetric.empty(),
                    TrendMetric.empty(),
                    TrendMetric.empty(),
                    TrendMetric.empty(),
                    TrendMetric.empty(),
                    TrendMetric.empty(),
                    TrendMetric.empty(),
                    0L,
                    BigDecimal.ZERO,
                    0.0,
                    0.0,
                    0.0,
                    0L
            );
        }
    }

    public record SalesTrendBucket(
            String key,
            String label,
            LocalDate periodStart,
            LocalDate periodEnd,
            BigDecimal grossSales,
            BigDecimal netSales,
            BigDecimal returnsAmount,
            BigDecimal discountAmount,
            BigDecimal vatAmount,
            long billCount,
            BigDecimal avgTicketValue
    ) {
    }

    public record HourlyPeakBucket(
            int hourOfDay,
            String hourLabel,
            long billCount,
            BigDecimal netSales
    ) {
    }

    public record PaymentMethodBreakdownRow(
            String paymentMethod,
            long billCount,
            BigDecimal amount,
            double sharePercent
    ) {
    }

    public record PosTrendAnalyticsResponse(
            LocalDate from,
            LocalDate to,
            LocalDate previousFrom,
            LocalDate previousTo,
            PosAnalyticsGranularity granularity,
            Long branchId,
            boolean companyWide,
            String businessType,
            String chartCurrency,
            List<String> availableCurrencies,
            AuthorizedSections authorizedSections,
            PosKpiSummary kpis,
            List<SalesTrendBucket> salesTrendSeries,
            List<HourlyPeakBucket> hourlyPeakSeries,
            List<PaymentMethodBreakdownRow> paymentMix
    ) {
    }

    public record CbmsPendingException(
            Long transactionId,
            String transactionNumber,
            LocalDate transactionDate,
            Instant completedAt,
            BigDecimal totalAmount,
            int retryCount,
            String cbmsResponse
    ) {
    }

    public record CashVarianceException(
            Long sessionId,
            String sessionNumber,
            String registerName,
            String cashierName,
            Instant closedAt,
            BigDecimal expectedCash,
            BigDecimal closingCashAmount,
            BigDecimal cashVariance
    ) {
    }

    public record StaleSessionException(
            Long sessionId,
            String sessionNumber,
            String registerName,
            String cashierName,
            Instant openedAt,
            long openHours,
            BigDecimal grossSales
    ) {
    }

    public record VoidReturnException(
            Long transactionId,
            String transactionNumber,
            String status,
            LocalDate transactionDate,
            String cashierName,
            String reason,
            BigDecimal totalAmount
    ) {
    }

    public record PosExceptionsResponse(
            Long branchId,
            boolean companyWide,
            String businessType,
            AuthorizedSections authorizedSections,
            List<CbmsPendingException> cbmsPending,
            List<CashVarianceException> cashVariances,
            List<StaleSessionException> staleSessions,
            List<VoidReturnException> recentVoidsAndReturns
    ) {
    }
}
