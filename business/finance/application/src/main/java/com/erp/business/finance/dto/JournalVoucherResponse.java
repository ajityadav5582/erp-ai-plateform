package com.erp.business.finance.dto;

import com.erp.business.finance.domain.JournalVoucherStatus;
import com.erp.business.finance.domain.JournalVoucherType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record JournalVoucherResponse(
        Long id,
        String voucherNumber,
        JournalVoucherType voucherType,
        LocalDate voucherDate,
        String voucherDateNp,
        Long fiscalYearId,
        Long branchId,
        JournalVoucherStatus status,
        BigDecimal totalDebit,
        BigDecimal totalCredit,
        String narration,
        String sourceModule,
        String sourceReference,
        Instant postedAt,
        String postedBy,
        Instant cancelledAt,
        String cancelledBy,
        String cancellationReason,
        List<JournalVoucherLineResponse> lines
) {}

