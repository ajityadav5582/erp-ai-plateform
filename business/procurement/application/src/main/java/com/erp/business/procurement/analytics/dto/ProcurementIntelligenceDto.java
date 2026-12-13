package com.erp.business.procurement.analytics.dto;

import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.AuthorizedSections;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Immutable API contracts for Phase 3 Procurement Forecasting, Burn-Rate,
 * Price-Creep, Lead-Time Drift, and Anomaly Detection.
 */
public final class ProcurementIntelligenceDto {

    private ProcurementIntelligenceDto() {
    }

    public record ForecastSummary(
            boolean authorized,
            long windowDays,
            BigDecimal currentPeriodSpend,
            BigDecimal previousPeriodSpend,
            BigDecimal currentDailyRunRate,
            BigDecimal previousDailyRunRate,
            Double runRateDeltaPercent,
            BigDecimal projectedNext30DaysSpend,
            BigDecimal projectedNext90DaysSpend,
            BigDecimal nearTermCashCommitment
    ) {
        public static ForecastSummary unauthorized(long windowDays) {
            return new ForecastSummary(
                    false, windowDays,
                    BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, BigDecimal.ZERO,
                    null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
            );
        }
    }

    public record BranchBurnRateRow(
            Long branchId,
            BigDecimal approvedDemandAmount,
            BigDecimal orderedAmount,
            BigDecimal billedSpendAmount,
            BigDecimal dailyRunRate,
            BigDecimal projectedNext30DaysSpend,
            Double demandUtilizationPercent
    ) {}

    public record PriceCreepAlert(
            Long itemId,
            String itemCode,
            String itemName,
            String uomCode,
            BigDecimal previousAvgPrice,
            BigDecimal currentAvgPrice,
            Double changePercent,
            BigDecimal currentQuantity,
            BigDecimal estimatedCostImpact,
            String latestSupplierName,
            String severity
    ) {}

    public record LeadTimeDriftAlert(
            Long supplierId,
            String supplierName,
            long deliveryCount,
            Double previousAvgLeadDays,
            Double currentAvgLeadDays,
            Double driftDays,
            Double currentOtdPercent,
            String severity
    ) {}

    public record ProcurementInsightAlert(
            String alertType,
            String severity,
            String title,
            String description,
            Long documentId,
            String documentNumber,
            LocalDate documentDate,
            BigDecimal amount
    ) {}

    public record ProcurementIntelligenceResponse(
            LocalDate from,
            LocalDate to,
            LocalDate previousFrom,
            LocalDate previousTo,
            Long branchId,
            boolean companyWide,
            String chartCurrency,
            List<String> availableCurrencies,
            AuthorizedSections authorizedSections,
            ForecastSummary forecast,
            List<BranchBurnRateRow> branchBurnRates,
            List<PriceCreepAlert> priceCreepAlerts,
            List<LeadTimeDriftAlert> leadTimeDriftAlerts,
            List<ProcurementInsightAlert> insightAlerts
    ) {}
}
