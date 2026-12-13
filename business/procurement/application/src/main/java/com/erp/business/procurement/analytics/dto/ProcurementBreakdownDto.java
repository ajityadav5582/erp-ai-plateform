package com.erp.business.procurement.analytics.dto;

import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.AuthorizedSections;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Immutable API contracts for Phase 2 Procurement Breakdown & Cost Intelligence.
 */
public final class ProcurementBreakdownDto {

    private ProcurementBreakdownDto() {
    }

    public record SupplierScorecardRow(
            Long supplierId,
            String supplierCode,
            String supplierName,
            String vatStatus,
            String panNumber,
            long orderCount,
            long invoiceCount,
            BigDecimal billedSpend,
            Double spendSharePercent,
            Double onTimeDeliveryPercent,
            BigDecimal returnedValue,
            Double returnRatePercent,
            BigDecimal openPayable
    ) {}

    public record ItemSpendRow(
            Long itemId,
            String itemCode,
            String itemName,
            String uomCode,
            BigDecimal totalQuantity,
            BigDecimal totalSpend,
            BigDecimal avgUnitPrice,
            long invoiceCount
    ) {}

    public record WarehouseSpendRow(
            Long warehouseId,
            String warehouseCode,
            String warehouseName,
            long receiptCount,
            BigDecimal receivedValue,
            BigDecimal landedCostAllocated,
            BigDecimal effectiveValue,
            Double sharePercent
    ) {}

    public record LandedCostChargeRow(
            String chargeType,
            long chargeCount,
            BigDecimal totalAmount,
            Double sharePercent
    ) {}

    public record LandedCostSummary(
            boolean authorized,
            BigDecimal totalBaseGoodsValue,
            BigDecimal totalLandedCost,
            Double upliftPercent,
            List<LandedCostChargeRow> charges
    ) {
        public static LandedCostSummary unauthorized() {
            return new LandedCostSummary(false, BigDecimal.ZERO, BigDecimal.ZERO, null, List.of());
        }
    }

    public record ApAgingBucket(
            String bucketKey,
            String label,
            long invoiceCount,
            BigDecimal amount,
            Double sharePercent
    ) {}

    public record PaymentMethodRow(
            String paymentMethod,
            long paymentCount,
            BigDecimal amount,
            Double sharePercent
    ) {}

    public record TaxCategoryRow(
            String taxCategory,
            BigDecimal lineAmount,
            BigDecimal taxableAmount,
            BigDecimal taxAmount
    ) {}

    public record TaxAndSettlementSummary(
            boolean authorized,
            BigDecimal tdsWithheldTotal,
            long receiptBackedInvoiceCount,
            BigDecimal receiptBackedInvoiceAmount,
            long directInvoiceCount,
            BigDecimal directInvoiceAmount,
            List<TaxCategoryRow> taxCategories,
            List<PaymentMethodRow> paymentMethods
    ) {
        public static TaxAndSettlementSummary unauthorized() {
            return new TaxAndSettlementSummary(
                    false, BigDecimal.ZERO, 0, BigDecimal.ZERO, 0, BigDecimal.ZERO, List.of(), List.of());
        }
    }

    public record ThreeWayVarianceRow(
            Long invoiceId,
            String invoiceNumber,
            LocalDate invoiceDate,
            String poNumber,
            String grnNumber,
            String supplierName,
            String itemCode,
            String itemName,
            String uomCode,
            String currency,
            BigDecimal poUnitPrice,
            BigDecimal billedUnitPrice,
            BigDecimal priceVariancePerUnit,
            Double priceVariancePercent,
            BigDecimal receivedQuantity,
            BigDecimal billedQuantity,
            BigDecimal qtyVariance,
            BigDecimal monetaryImpact
    ) {}

    public record ProcurementBreakdownsResponse(
            LocalDate from,
            LocalDate to,
            Long branchId,
            boolean companyWide,
            String chartCurrency,
            List<String> availableCurrencies,
            AuthorizedSections authorizedSections,
            BigDecimal totalBilledSpend,
            List<SupplierScorecardRow> topSuppliers,
            List<ItemSpendRow> topItems,
            List<WarehouseSpendRow> warehouses,
            LandedCostSummary landedCost,
            List<ApAgingBucket> apAging,
            TaxAndSettlementSummary taxAndSettlement,
            List<ThreeWayVarianceRow> threeWayVariances
    ) {}
}
