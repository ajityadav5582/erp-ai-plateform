package com.erp.business.procurement.analytics.dto;

import com.erp.business.procurement.analytics.AnalyticsGranularity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Immutable API contracts for Phase 1 of the Procurement Analytical & Trend Dashboard.
 */
public final class ProcurementAnalyticsDto {

    private ProcurementAnalyticsDto() {
    }

    public record CurrencyAmount(
            String currency,
            BigDecimal amount
    ) {}

    public record TrendKpiMetric(
            boolean authorized,
            long currentCount,
            long previousCount,
            List<CurrencyAmount> currentByCurrency,
            List<CurrencyAmount> previousByCurrency,
            Double deltaPercent
    ) {
        public static TrendKpiMetric unauthorized() {
            return new TrendKpiMetric(false, 0, 0, List.of(), List.of(), null);
        }
    }

    public record SnapshotPayableKpi(
            boolean authorized,
            long unpaidCount,
            long overdueCount,
            long over180Count,
            List<CurrencyAmount> unpaidByCurrency,
            List<CurrencyAmount> overdueByCurrency,
            List<CurrencyAmount> over180ByCurrency,
            List<CurrencyAmount> unallocatedAdvanceByCurrency
    ) {
        public static SnapshotPayableKpi unauthorized() {
            return new SnapshotPayableKpi(false, 0, 0, 0, List.of(), List.of(), List.of(), List.of());
        }
    }

    public record OpenCommitmentKpi(
            boolean authorized,
            long openOrderCount,
            long overdueDeliveryCount,
            List<CurrencyAmount> openCommitmentByCurrency
    ) {
        public static OpenCommitmentKpi unauthorized() {
            return new OpenCommitmentKpi(false, 0, 0, List.of());
        }
    }

    public record CycleEfficiencyKpi(
            boolean authorized,
            long pendingApprovalCount,
            Double avgApprovalHours,
            Double avgPrToPoDays,
            Double avgPoToGrnDays,
            Double onTimeDeliveryRatePercent
    ) {
        public static CycleEfficiencyKpi unauthorized() {
            return new CycleEfficiencyKpi(false, 0, null, null, null, null);
        }
    }

    public record KpiSummary(
            TrendKpiMetric invoicedSpend,
            TrendKpiMetric committedPoValue,
            TrendKpiMetric goodsReceivedValue,
            TrendKpiMetric paymentsDisbursed,
            TrendKpiMetric returnsPosted,
            OpenCommitmentKpi openCommitments,
            SnapshotPayableKpi payablesSnapshot,
            CycleEfficiencyKpi cycleEfficiency
    ) {}

    public record SpendFlowBucket(
            String bucketKey,
            String label,
            String secondaryLabel,
            BigDecimal poCommitted,
            BigDecimal grnReceived,
            BigDecimal invoicedSpend,
            BigDecimal paymentsDisbursed,
            BigDecimal returnsPosted
    ) {}

    public record LifecycleStage(
            String stageKey,
            String label,
            boolean authorized,
            long documentCount,
            List<CurrencyAmount> amountByCurrency,
            Double conversionRatePercent,
            Double avgLeadDays
    ) {}

    public record AuthorizedSections(
            boolean requisitions,
            boolean purchaseOrders,
            boolean goodsReceipts,
            boolean purchaseInvoices,
            boolean purchaseReturns,
            boolean supplierPayments
    ) {}

    public record ProcurementTrendAnalyticsResponse(
            LocalDate from,
            LocalDate to,
            LocalDate previousFrom,
            LocalDate previousTo,
            AnalyticsGranularity granularity,
            Long branchId,
            boolean companyWide,
            String chartCurrency,
            List<String> availableCurrencies,
            AuthorizedSections authorizedSections,
            KpiSummary kpis,
            List<SpendFlowBucket> spendFlowSeries,
            List<LifecycleStage> lifecycleFunnel
    ) {}

    public record OverduePoException(
            Long id,
            String poNumber,
            String supplierName,
            LocalDate orderDate,
            LocalDate expectedDeliveryDate,
            long daysOverdue,
            String currency,
            BigDecimal totalAmount,
            BigDecimal outstandingAmount,
            String status
    ) {}

    public record OverdueInvoiceException(
            Long id,
            String invoiceNumber,
            String supplierName,
            LocalDate invoiceDate,
            LocalDate dueDate,
            long daysOverdue,
            String currency,
            BigDecimal totalAmount,
            BigDecimal balanceAmount,
            String status
    ) {}

    public record FailedStockPostException(
            String documentType,
            Long id,
            String documentNumber,
            LocalDate documentDate,
            String supplierName,
            String warehouseName,
            String stockPostStatus,
            String stockPostError
    ) {}

    public record AgingApprovalException(
            Long id,
            String prNumber,
            Long branchId,
            String priority,
            Instant submittedAt,
            long daysWaiting,
            String currency,
            BigDecimal estimatedTotalAmount
    ) {}

    public record ProcurementExceptionsResponse(
            Long branchId,
            boolean companyWide,
            AuthorizedSections authorizedSections,
            List<OverduePoException> overdueDeliveries,
            List<OverdueInvoiceException> overdueInvoices,
            List<FailedStockPostException> failedStockPosts,
            List<AgingApprovalException> agingApprovals
    ) {}
}
