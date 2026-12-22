package com.erp.business.sales.interfaces.invoice;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Cross-module contract for generating AR SalesInvoices from Petrol Pump vehicle credit slips
 * without double-deducting inventory (which is handled at shift closing by FuelMeterShiftService).
 */
public interface FuelCreditInvoicePort {

    record CreditSlipInvoiceCommand(
            Long customerId,
            Long branchId,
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
}

