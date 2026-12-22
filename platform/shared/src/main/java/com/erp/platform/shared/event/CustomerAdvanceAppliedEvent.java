package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Reclassifies a customer advance liability into accounts receivable. */
public record CustomerAdvanceAppliedEvent(
        Long tenantId, Long companyId, Long branchId, Long receiptId, Long allocationId,
        String receiptNumber, Long customerId, String customerName, BigDecimal amount,
        LocalDate applicationDate) {}
