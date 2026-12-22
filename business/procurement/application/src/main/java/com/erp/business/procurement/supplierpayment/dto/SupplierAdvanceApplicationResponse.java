package com.erp.business.procurement.supplierpayment.dto;

import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceStatus;
import java.math.BigDecimal;
import java.util.List;

public record SupplierAdvanceApplicationResponse(String invoiceNumber, BigDecimal appliedAmount, BigDecimal balanceDue, PurchaseInvoiceStatus status, List<AppliedAdvance> applications) {
    public record AppliedAdvance(String paymentNumber, BigDecimal amount) {}
}
