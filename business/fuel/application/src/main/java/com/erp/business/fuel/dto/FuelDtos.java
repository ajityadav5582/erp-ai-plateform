package com.erp.business.fuel.dto;

import com.erp.business.fuel.domain.FuelDipStatus;
import com.erp.business.fuel.domain.FuelShiftName;
import com.erp.business.fuel.domain.FuelShiftStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Request/response DTOs shared by the fuel API and application services.
 */
public final class FuelDtos {

    private FuelDtos() {
    }

    public enum AttendantCashVarianceStatus {
        SHORT,
        OVER,
        BALANCED
    }

    public record AttendantCashVariancePeriodTotals(
            int totalShifts,
            BigDecimal totalExpectedCash,
            BigDecimal totalActualCash,
            BigDecimal totalShortAmount,
            BigDecimal totalOverAmount,
            BigDecimal netVariance
    ) {
    }

    public record AttendantCashVarianceReportResponse(
            List<AttendantCashVarianceRowDto> shifts,
            List<AttendantCashVarianceSummaryDto> summaries,
            AttendantCashVariancePeriodTotals totals
    ) {
    }

    public record AttendantCashVarianceRowDto(
            Long shiftId,
            String shiftNumber,
            LocalDate shiftDateAd,
            String shiftDateBs,
            String shiftLabel,
            Long attendantId,
            String attendantName,
            BigDecimal expectedCash,
            BigDecimal actualCashCollected,
            BigDecimal digitalAmount,
            BigDecimal creditSlipAmount,
            BigDecimal cashVariance,
            AttendantCashVarianceStatus varianceStatus,
            String status,
            String notes
    ) {
    }

    public record AttendantCashVarianceSummaryDto(
            Long attendantId,
            String attendantName,
            int shiftCount,
            int shortShiftCount,
            int overShiftCount,
            int balancedShiftCount,
            BigDecimal totalExpectedCash,
            BigDecimal totalActualCash,
            BigDecimal totalShortAmount,
            BigDecimal totalOverAmount,
            BigDecimal netVariance
    ) {
    }

    public record BatchNozzleReadingsRequest(List<SaveNozzleReadingRequest> readings) {
    }

    public record CloseFuelShiftRequest(
            BigDecimal cashCollected,
            BigDecimal digitalCollected,
            List<SaveNozzleReadingRequest> readings,
            String notes
    ) {
    }

    public record FuelCreditSlipResponse(
            Long id,
            Long fiscalYearId,
            Long shiftId,
            String slipNo,
            Long customerId,
            String vehicleNo,
            String driverName,
            Long fuelItemId,
            String fuelItemName,
            BigDecimal liters,
            BigDecimal unitPrice,
            BigDecimal amount,
            Long salesInvoiceId,
            String notes
    ) {
    }

    public record FuelCreditSlipStatementResponse(
            List<FuelCreditSlipStatementRow> rows,
            BigDecimal totalLiters,
            BigDecimal totalAmountNpr,
            BigDecimal totalPaidNpr,
            BigDecimal totalOutstandingNpr
    ) {
    }

    public record FuelCreditSlipStatementRow(
            Long slipId,
            LocalDate dateAd,
            String dateBs,
            Long branchId,
            String branchName,
            String shiftNumber,
            String slipNumber,
            Long customerId,
            String customerName,
            String customerCode,
            String vehicleNo,
            String driverName,
            Long fuelItemId,
            String fuelName,
            BigDecimal liters,
            BigDecimal rateNpr,
            BigDecimal amountNpr,
            Long invoiceId,
            String invoiceNumber,
            String invoiceStatus,
            BigDecimal paidAmountNpr,
            BigDecimal balanceDueNpr
    ) {
    }

    public record FuelDsrRowResponse(
            LocalDate dateAd,
            String dateBs,
            Long tankId,
            Long branchId,
            String branchName,
            String tankCode,
            String tankName,
            Long fuelItemId,
            String fuelName,
            Long warehouseId,
            BigDecimal openingBookStockL,
            BigDecimal receiptsL,
            BigDecimal netSalesL,
            BigDecimal closingBookStockL,
            BigDecimal dipMm,
            BigDecimal physicalDipL,
            BigDecimal waterLevelMm,
            BigDecimal varianceL,
            BigDecimal costRate,
            BigDecimal varianceAmountNpr
    ) {
    }

    public record FuelMeterShiftResponse(
            Long id,
            Long branchId,
            Long fiscalYearId,
            String branchName,
            String shiftNumber,
            LocalDate shiftDate,
            FuelShiftName shiftName,
            String attendantName,
            Long cashierUserId,
            FuelShiftStatus status,
            BigDecimal totalGrossLiters,
            BigDecimal totalTestingLiters,
            BigDecimal totalNetLiters,
            BigDecimal totalSalesAmount,
            BigDecimal totalCashCollected,
            BigDecimal totalDigitalCollected,
            BigDecimal totalCreditAmount,
            BigDecimal cashShortOver,
            String notes,
            Instant closedAt,
            List<FuelNozzleReadingResponse> readings,
            List<FuelCreditSlipResponse> creditSlips
    ) {
    }

    public record FuelNozzleReadingResponse(
            Long id,
            Long nozzleId,
            String nozzleCode,
            String nozzleName,
            String dispenserName,
            Long tankId,
            String tankCode,
            Long fuelItemId,
            String fuelItemName,
            BigDecimal openingMeter,
            BigDecimal closingMeter,
            BigDecimal grossLiters,
            BigDecimal testingLiters,
            BigDecimal netBillableLiters,
            BigDecimal unitPrice,
            BigDecimal salesAmount
    ) {
    }

    public record FuelNozzleResponse(
            Long id,
            Long branchId,
            String branchName,
            String code,
            String name,
            String dispenserName,
            Long tankId,
            String tankCode,
            String tankName,
            Long fuelItemId,
            String fuelItemName,
            String fuelItemSku,
            BigDecimal currentMeterReading,
            BigDecimal unitPrice,
            Boolean isActive
    ) {
    }

    public record FuelSalesMarginResponse(
            List<FuelSalesMarginRow> rows,
            FuelSalesMarginTotals totals
    ) {
    }

    public record FuelSalesMarginRow(
            Long fuelItemId,
            String fuelName,
            BigDecimal grossDispensedL,
            BigDecimal testingL,
            BigDecimal netSalesL,
            BigDecimal avgSellingRateNpr,
            BigDecimal salesRevenueNpr,
            BigDecimal avgCostRateNpr,
            BigDecimal totalCogsNpr,
            BigDecimal grossMarginNpr,
            BigDecimal marginPercent,
            BigDecimal dipVarianceL,
            BigDecimal dipVarianceNpr,
            BigDecimal netAdjustedMarginNpr
    ) {
    }

    public record FuelSalesMarginTotals(
            BigDecimal totalGrossL,
            BigDecimal totalTestingL,
            BigDecimal totalNetSalesL,
            BigDecimal totalRevenueNpr,
            BigDecimal totalCogsNpr,
            BigDecimal totalGrossMarginNpr,
            BigDecimal overallMarginPercent,
            BigDecimal totalDipVarianceL,
            BigDecimal totalDipVarianceNpr,
            BigDecimal totalNetAdjustedMarginNpr
    ) {
    }

    public record FuelTankDipResponse(
            Long id,
            Long branchId,
            Long fiscalYearId,
            String branchName,
            Long tankId,
            String tankCode,
            String tankName,
            Long fuelItemId,
            String fuelItemName,
            LocalDate dipDate,
            BigDecimal dipMm,
            BigDecimal physicalLiters,
            BigDecimal bookLiters,
            BigDecimal varianceLiters,
            BigDecimal waterLevelMm,
            BigDecimal temperatureC,
            String notes,
            FuelDipStatus status,
            Long stockAdjustmentId,
            Instant createdAt
    ) {
    }

    public record FuelTankResponse(
            Long id,
            Long branchId,
            String branchName,
            String code,
            String name,
            Long fuelItemId,
            String fuelItemName,
            String fuelItemSku,
            String uomCode,
            Long warehouseId,
            String warehouseName,
            BigDecimal capacityLiters,
            BigDecimal currentBookLiters,
            BigDecimal liveStockLiters,
            BigDecimal lastDipMm,
            BigDecimal lastDipLiters,
            Instant lastDipAt,
            Boolean isActive
    ) {
    }

    public record OpenFuelShiftRequest(
            Long branchId,
            LocalDate shiftDate,
            FuelShiftName shiftName,
            String attendantName,
            String notes
    ) {
    }

    public record RecordFuelCreditSlipRequest(
            String slipNo,
            Long customerId,
            String vehicleNo,
            String driverName,
            Long fuelItemId,
            BigDecimal liters,
            BigDecimal unitPrice,
            BigDecimal amount,
            String notes
    ) {
    }

    public record RecordFuelTankDipRequest(
            Long tankId,
            LocalDate dipDate,
            BigDecimal dipMm,
            BigDecimal physicalLiters,
            BigDecimal waterLevelMm,
            BigDecimal temperatureC,
            String notes,
            Boolean postAdjustment
    ) {
    }

    public record SaveFuelNozzleRequest(
            Long branchId,
            String code,
            String name,
            String dispenserName,
            Long tankId,
            Long fuelItemId,
            BigDecimal currentMeterReading,
            BigDecimal unitPrice,
            Boolean isActive
    ) {
    }

    public record SaveFuelTankRequest(
            Long branchId,
            String code,
            String name,
            Long fuelItemId,
            Long warehouseId,
            BigDecimal capacityLiters,
            Boolean isActive
    ) {
    }

    public record SaveNozzleReadingRequest(
            Long nozzleId,
            BigDecimal closingMeter,
            BigDecimal testingLiters,
            BigDecimal unitPrice
    ) {
    }
}