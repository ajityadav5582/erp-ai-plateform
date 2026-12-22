package com.erp.business.sales.interfaces.invoice;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Cross-module contract for generating AR SalesInvoices from Petrol Pump vehicle credit slips
 * without double-deducting inventory (which is handled at shift closing by FuelMeterShiftService).
 */
public interface FuelCreditInvoicePort {

    record CreditSlipInvoiceCommand(
            Long customerId,
            Long branchId,
            Long fiscalYearId,
            LocalDate invoiceDate,
            Long fuelItemId,
            BigDecimal liters,
            BigDecimal unitPrice,
            String vehicleNo,
            String slipNo,
            String driverName,
            String notes
    ) {}

    Long createCreditSlipInvoice(Long tenantId, Long companyId, CreditSlipInvoiceCommand command);

    record WalkInFuelLine(
            Long fuelItemId,
            BigDecimal liters,
            BigDecimal unitPrice,
            BigDecimal amount
    ) {}

    record WalkInFuelSalesCommand(
            Long branchId,
            Long fiscalYearId,
            LocalDate invoiceDate,
            String shiftNumber,
            BigDecimal cashCollected,
            BigDecimal digitalCollected,
            List<WalkInFuelLine> lines,
            String notes
    ) {}

    record WalkInFuelInvoiceSummary(
            Long invoiceId,
            BigDecimal taxableAmount,
            BigDecimal exemptAmount,
            BigDecimal nonTaxableAmount,
            BigDecimal vatAmount,
            BigDecimal totalAmount
    ) {}

    Long createWalkInFuelSalesInvoice(Long tenantId, Long companyId, WalkInFuelSalesCommand command);

    WalkInFuelInvoiceSummary createWalkInFuelSalesInvoiceSummary(
            Long tenantId,
            Long companyId,
            WalkInFuelSalesCommand command
    );
}

