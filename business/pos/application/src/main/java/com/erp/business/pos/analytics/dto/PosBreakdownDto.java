package com.erp.business.pos.analytics.dto;

import com.erp.business.pos.analytics.dto.PosAnalyticsDto.AuthorizedSections;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Phase 2 POS analytics response contracts: top items, register/cashier/branch
 * leaderboards, tax/credit exposure, and business-type adaptive Hospitality vs.
 * Counter Retail / Services lenses.
 */
public final class PosBreakdownDto {

    private PosBreakdownDto() {
    }

    public record ItemSalesRow(
            Long itemId,
            String itemCode,
            String itemName,
            String uomCode,
            BigDecimal unitsSold,
            long billCount,
            BigDecimal grossRevenue,
            double avgDiscountPercent,
            double revenueSharePercent,
            double barcodeRatePercent
    ) {
    }

    public record RegisterPerformanceRow(
            Long registerId,
            String registerCode,
            String registerName,
            Long branchId,
            String warehouseName,
            String status,
            boolean hasOpenSession,
            long billCount,
            long voidCount,
            BigDecimal netSales,
            BigDecimal avgTicketValue,
            double sharePercent
    ) {
    }

    public record CashierScorecardRow(
            String cashierId,
            String cashierName,
            long completedBills,
            long voidCount,
            double voidRatePercent,
            BigDecimal grossSales,
            BigDecimal discountAmount,
            BigDecimal avgTicketValue,
            long sessionsCount,
            BigDecimal netCashVariance
    ) {
    }

    public record BranchComparisonRow(
            Long branchId,
            long completedBills,
            long voidCount,
            long returnCount,
            BigDecimal grossSales,
            BigDecimal netSales,
            BigDecimal avgTicketValue,
            double sharePercent
    ) {
    }

    public record CreditCustomerRow(
            Long customerId,
            String customerName,
            long billCount,
            BigDecimal amount
    ) {
    }

    public record TaxAndCreditSummary(
            long taxInvoiceCount,
            BigDecimal taxInvoiceAmount,
            long nonTaxBillCount,
            BigDecimal nonTaxBillAmount,
            long creditSalesCount,
            BigDecimal creditSalesAmount,
            List<CreditCustomerRow> topCreditCustomers
    ) {
    }

    // ---- Hospitality Lens (RESTAURANT / CAFE / HOTEL) ----

    public record OrderChannelRow(
            String orderType,
            long billCount,
            BigDecimal salesAmount,
            BigDecimal serviceChargeAmount,
            BigDecimal deliveryChargeAmount,
            double sharePercent
    ) {
    }

    public record DeliveryPartnerRow(
            String deliveryPartner,
            long billCount,
            BigDecimal salesAmount
    ) {
    }

    public record TableFloorSummary(
            long totalTables,
            long freeTables,
            long occupiedTables,
            long orderedTables,
            long billingTables,
            long cleaningTables,
            long totalSeats,
            long completedTableSessions,
            Double avgDiningMinutes
    ) {
    }

    public record KitchenStationRow(
            String station,
            long orderLineCount,
            BigDecimal totalQuantity,
            BigDecimal modifierRevenue,
            long activePendingLines
    ) {
    }

    public record WaiterPerformanceRow(
            String waiterName,
            long kotCount,
            long servedCount,
            long cancelledCount
    ) {
    }

    public record RoomChargeSummary(
            long roomChargeCount,
            BigDecimal roomChargeAmount,
            long distinctRooms
    ) {
    }

    public record HospitalityBreakdown(
            List<OrderChannelRow> channels,
            List<DeliveryPartnerRow> deliveryPartners,
            TableFloorSummary tableFloor,
            List<KitchenStationRow> kitchenStations,
            List<WaiterPerformanceRow> waiters,
            RoomChargeSummary hotelRoomCharges
    ) {
    }

    // ---- Counter Retail / Pharmacy / Grocery / Services Lens ----

    public record BasketMetricsSummary(
            long totalCompletedBills,
            double avgLinesPerBill,
            double avgUnitsPerBill,
            long singleItemBillCount,
            long multiItemBillCount,
            long abandonedParkedCount,
            long scannedLineCount,
            long manualOrGridLineCount,
            double barcodeScanAdoptionPercent,
            long activeQuickItemTilesCount
    ) {
    }

    public record HighReturnItemRow(
            Long itemId,
            String itemCode,
            String itemName,
            BigDecimal returnedQuantity,
            BigDecimal returnedAmount,
            long eventCount
    ) {
    }

    public record CounterRetailBreakdown(
            BasketMetricsSummary basketMetrics,
            List<HighReturnItemRow> highReturnItems
    ) {
    }

    public record PosBreakdownsResponse(
            LocalDate from,
            LocalDate to,
            Long branchId,
            boolean companyWide,
            String businessType,
            String chartCurrency,
            List<String> availableCurrencies,
            AuthorizedSections authorizedSections,
            BigDecimal totalNetSales,
            List<ItemSalesRow> topItems,
            List<RegisterPerformanceRow> registers,
            List<CashierScorecardRow> cashiers,
            List<BranchComparisonRow> branches,
            TaxAndCreditSummary taxAndCredit,
            HospitalityBreakdown hospitality,
            CounterRetailBreakdown counterRetail
    ) {
    }
}
