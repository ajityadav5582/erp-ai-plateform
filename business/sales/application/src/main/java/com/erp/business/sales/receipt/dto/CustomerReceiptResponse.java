package com.erp.business.sales.receipt.dto;

import com.erp.business.sales.receipt.domain.PaymentMethod;
import com.erp.business.sales.receipt.domain.ReceiptStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Read model for a customer receipt.
 */
public record CustomerReceiptResponse(
        Long id,
        Long tenantId,
        Long companyId,
        String receiptNumber,
        Long fiscalYearId,
        Long branchId,
        Long invoiceId,
        String invoiceNumber,
        Long customerId,
        String customerCode,
        String customerName,
        BigDecimal amount,
        BigDecimal unallocatedAmount,
        List<ReceiptAllocationResponse> allocations,
        PaymentMethod paymentMethod,
        LocalDate receiptDate,
        String reference,
        String notes,
        java.time.LocalDate chequeDate,
        String bounceReason,
        ReceiptStatus status,
        Integer version
) {
}
