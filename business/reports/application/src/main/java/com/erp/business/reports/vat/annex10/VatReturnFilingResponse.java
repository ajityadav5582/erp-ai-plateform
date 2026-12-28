package com.erp.business.reports.vat.annex10;

import com.erp.platform.common.nepali.date.BsCalendarData;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Read model for a filed monthly VAT return and the company's resulting Books Lock Date.
 */
public record VatReturnFilingResponse(
        Long id,
        Long companyId,
        Long fiscalYearId,
        int bsYear,
        int bsMonth,
        String bsMonthName,
        LocalDate periodStartDate,
        LocalDate periodEndDate,
        String submissionNumber,
        LocalDate filedDate,
        BigDecimal outputVat,
        BigDecimal inputVat,
        BigDecimal netVatPayable,
        String notes,
        Long filedBy,
        Instant createdAt,
        Instant updatedAt,
        LocalDate companyBooksLockDate
) {
    public static VatReturnFilingResponse from(VatReturn entity, LocalDate companyBooksLockDate) {
        int month = entity.getBsMonth();
        String monthName = month >= 1 && month <= 12
                ? BsCalendarData.MONTH_NAMES_EN[month]
                : "Month " + month;
        return new VatReturnFilingResponse(
                entity.getId(),
                entity.getCompanyId(),
                entity.getFiscalYearId(),
                entity.getBsYear(),
                entity.getBsMonth(),
                monthName,
                entity.getPeriodStartDate(),
                entity.getPeriodEndDate(),
                entity.getSubmissionNumber(),
                entity.getFiledDate(),
                entity.getOutputVat(),
                entity.getInputVat(),
                entity.getNetVatPayable(),
                entity.getNotes(),
                entity.getFiledBy(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                companyBooksLockDate
        );
    }
}
