package com.erp.business.sales.customer.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Complete chronological Statement of Account for a customer across a given date range.
 * (ग्राहक खाता विवरण - चलिरहेको मौज्दात सहित)
 */
public record CustomerStatementResponse(
        Long customerId,
        String customerCode,
        String customerName,
        String customerPan,
        String currency,
        LocalDate fromDate,
        LocalDate toDate,
        BigDecimal openingBalance,
        BigDecimal totalInvoiced,
        BigDecimal totalReceived,
        BigDecimal totalReturns,
        BigDecimal closingBalance,
        List<CustomerStatementLineResponse> lines
) {
}

