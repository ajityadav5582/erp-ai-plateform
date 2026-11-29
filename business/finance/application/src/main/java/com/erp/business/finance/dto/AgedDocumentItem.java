package com.erp.business.finance.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record AgedDocumentItem(
        Long voucherId,
        String voucherNumber,
        LocalDate voucherDate,
        String voucherDateNp,
        LocalDate dueDate,
        long daysOverdue,
        BigDecimal totalAmount,
        BigDecimal settledAmount,
        BigDecimal balanceAmount,
        String agingBucket
) {}

