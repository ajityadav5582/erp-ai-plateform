package com.erp.business.sales.customer.dto;

import com.erp.business.sales.customer.domain.CustomerType;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Unified Customer 360° summary DTO combining customer metadata and live
 * branch-scoped (or consolidated) financial KPIs.
 */
public record CustomerOverviewResponse(
        Long id,
        String name,
        String code,
        CustomerType type,
        String panNumber,
        Boolean vatRegistered,
        String phone,
        String email,
        String address,
        BigDecimal creditLimit,
        Integer paymentTermsDays,
        String currency,
        Boolean isActive,
        Long branchId,
        boolean consolidated,
        LocalDate fromDate,
        LocalDate toDate,
        BigDecimal totalInvoiced,
        BigDecimal totalReceived,
        BigDecimal openBalance,
        BigDecimal unallocatedAdvance,
        BigDecimal availableCredit,
        BigDecimal pendingChequesAmount,
        int pendingChequesCount
) {
}
