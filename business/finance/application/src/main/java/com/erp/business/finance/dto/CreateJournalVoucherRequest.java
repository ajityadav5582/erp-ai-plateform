package com.erp.business.finance.dto;

import com.erp.business.finance.domain.JournalVoucherType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;

public record CreateJournalVoucherRequest(
        @NotNull(message = "Voucher type is required (भौचर प्रकार अनिवार्य छ)")
        JournalVoucherType voucherType,
        @NotNull(message = "Voucher date is required (भौचर मिति अनिवार्य छ)")
        LocalDate voucherDate,
        Long fiscalYearId,
        Long branchId,
        @NotBlank(message = "Narration is mandatory in Nepal accounting (कैफियत अनिवार्य छ)")
        String narration,
        String sourceModule,
        String sourceReference,
        String referenceNumber,
        @NotEmpty(message = "At least two lines are required for a double entry voucher (दोहोरो लेखाका लागि कम्तिमा दुई हरफ आवश्यक छ)")
        @Valid
        List<JournalVoucherLineRequest> lines,
        Boolean postImmediately
) {
    public CreateJournalVoucherRequest(
            JournalVoucherType voucherType,
            LocalDate voucherDate,
            Long fiscalYearId,
            Long branchId,
            String narration,
            String sourceModule,
            String sourceReference,
            List<JournalVoucherLineRequest> lines,
            Boolean postImmediately
    ) {
        this(voucherType, voucherDate, fiscalYearId, branchId, narration, sourceModule, sourceReference, null, lines, postImmediately);
    }

    public String resolveSourceReference() {
        if (sourceReference != null && !sourceReference.isBlank()) {
            return sourceReference.trim();
        }
        if (referenceNumber != null && !referenceNumber.isBlank()) {
            return referenceNumber.trim();
        }
        return null;
    }
}

