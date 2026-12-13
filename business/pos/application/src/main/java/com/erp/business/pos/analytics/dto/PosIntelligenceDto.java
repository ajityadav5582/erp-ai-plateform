package com.erp.business.pos.analytics.dto;

import com.erp.business.pos.analytics.dto.PosAnalyticsDto.AuthorizedSections;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Phase 3 POS predictive and anomaly intelligence response contracts:
 * sales run-rate & weekday seasonality forecast, branch velocity comparison,
 * shrinkage/leakage anomaly alerts, and warehouse stockout days-of-cover warnings.
 */
public final class PosIntelligenceDto {

    private PosIntelligenceDto() {
    }

    public record DayOfWeekSalesRow(
            int dayOfWeek,
            String dayLabel,
            long billCount,
            BigDecimal totalNetSales,
            BigDecimal avgDailySales,
            double indexVsAverage
    ) {
    }

    public record SalesForecastSummary(
            boolean authorized,
            long windowDays,
            BigDecimal currentPeriodNetSales,
            BigDecimal previousPeriodNetSales,
            BigDecimal currentDailyRunRate,
            BigDecimal previousDailyRunRate,
            Double runRateDeltaPercent,
            BigDecimal projectedNext7DaysSales,
            BigDecimal projectedNext30DaysSales,
            List<DayOfWeekSalesRow> dayOfWeekPattern
    ) {
        public static SalesForecastSummary unauthorized(long windowDays) {
            return new SalesForecastSummary(
                    false,
                    windowDays,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    null,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    List.of()
            );
        }
    }

    public record BranchPosVelocityRow(
            Long branchId,
            long completedBills,
            BigDecimal netSales,
            BigDecimal dailyRunRate,
            BigDecimal projectedNext30DaysSales,
            double voidReturnRatePercent,
            long cbmsPendingCount
    ) {
    }

    public record ShrinkageRiskAlert(
            String alertType,
            String severity,
            String title,
            String description,
            Long referenceId,
            String referenceCode,
            LocalDate eventDate,
            BigDecimal impactAmount
    ) {
    }

    public record StockoutRiskRow(
            Long itemId,
            String itemCode,
            String itemName,
            String uomCode,
            Long warehouseId,
            String warehouseName,
            BigDecimal unitsSoldInWindow,
            BigDecimal dailyVelocityUnits,
            BigDecimal availableStock,
            BigDecimal reorderLevel,
            Double daysOfCover,
            String severity
    ) {
    }

    public record PosIntelligenceResponse(
            LocalDate from,
            LocalDate to,
            LocalDate previousFrom,
            LocalDate previousTo,
            Long branchId,
            boolean companyWide,
            String businessType,
            String chartCurrency,
            List<String> availableCurrencies,
            AuthorizedSections authorizedSections,
            SalesForecastSummary forecast,
            List<BranchPosVelocityRow> branchVelocities,
            List<ShrinkageRiskAlert> shrinkageAlerts,
            List<StockoutRiskRow> stockoutRisks
    ) {
    }
}
