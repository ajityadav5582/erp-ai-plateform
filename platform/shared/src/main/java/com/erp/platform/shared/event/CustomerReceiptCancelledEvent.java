package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Reverses the GL effect of a previously posted customer receipt. */
public record CustomerReceiptCancelledEvent(
        Long tenantId, Long companyId, Long branchId, Long receiptId, String receiptNumber,
        Long customerId, String customerName, BigDecimal amount, BigDecimal allocatedAmount,
        BigDecimal unallocatedAmount, Long depositAccountId, String paymentMethod,
        LocalDate receiptDate, String reason) {}
