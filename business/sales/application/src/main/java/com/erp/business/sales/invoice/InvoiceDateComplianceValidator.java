package com.erp.business.sales.invoice;

import com.erp.business.sales.invoice.dto.InvoiceDateConstraintsResponse;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Single source of truth for Nepal IRD electronic billing invoice date compliance:
 * <ol>
 *   <li>Fiscal year must not be locked ({@code company_fiscal_years.is_locked == false}).</li>
 *   <li>No future dating ({@code invoiceDate <= today} in Asia/Kathmandu).</li>
 *   <li>Within active fiscal year bounds ({@code start_date_ad <= invoiceDate <= end_date_ad}).</li>
 *   <li>On or after Books Start Date (if {@code books_start_date} is set).</li>
 *   <li>Strictly after Books Lock Date (if {@code books_lock_date} is set, reject {@code invoiceDate <= books_lock_date}).</li>
 *   <li>Chronological sequence (if a prior ISSUED invoice exists in same company/branch/fiscal year, reject {@code invoiceDate < maxIssuedInvoiceDate}).</li>
 * </ol>
 */
@Component
public class InvoiceDateComplianceValidator {

    public static final ZoneId NEPAL_ZONE = ZoneId.of("Asia/Kathmandu");

    private final CompanyRepository companyRepository;
    private final CompanyFiscalYearRepository fiscalYearRepository;
    private final SalesInvoiceRepository invoiceRepository;
    private final Clock clock;

    @Autowired
    public InvoiceDateComplianceValidator(CompanyRepository companyRepository,
                                          @Autowired(required = false) CompanyFiscalYearRepository fiscalYearRepository,
                                          SalesInvoiceRepository invoiceRepository) {
        this(companyRepository, fiscalYearRepository, invoiceRepository, Clock.system(NEPAL_ZONE));
    }

    public InvoiceDateComplianceValidator(CompanyRepository companyRepository,
                                          CompanyFiscalYearRepository fiscalYearRepository,
                                          SalesInvoiceRepository invoiceRepository,
                                          Clock clock) {
        this.companyRepository = companyRepository;
        this.fiscalYearRepository = fiscalYearRepository;
        this.invoiceRepository = invoiceRepository;
        this.clock = clock != null ? clock : Clock.system(NEPAL_ZONE);
    }

    public void validate(Long tenantId, Long companyId, Long branchId, Long fiscalYearId, LocalDate invoiceDate) {
        validate(tenantId, companyId, branchId, fiscalYearId, invoiceDate, true);
    }

    /**
     * Validates invoice date compliance for asynchronous POS-to-SalesInvoice
     * materialization, preserving the original {@code PosTransaction} date and
     * skipping only the chronological-sequence check so out-of-order background
     * retries never permanently fail a completed sale.
     */
    public void validateForPosMaterialization(Long tenantId, Long companyId, Long branchId,
                                              Long fiscalYearId, LocalDate invoiceDate) {
        validate(tenantId, companyId, branchId, fiscalYearId, invoiceDate, false);
    }

    private void validate(Long tenantId, Long companyId, Long branchId,
                          Long fiscalYearId, LocalDate invoiceDate, boolean checkChronologicalSequence) {
        CompanyFiscalYear fy = resolveFiscalYear(tenantId, companyId, fiscalYearId);

        // 1. Fiscal year is not locked
        if (fy != null && fy.isLocked()) {
            throw FiscalYearOperationException.locked(
                    "Cannot create or issue invoice: Fiscal year " + fy.getCode()
                            + " (" + fy.getName() + ") is locked.");
        }

        // 2. No future dating
        if (invoiceDate == null) {
            throw new IllegalArgumentException("Invoice date is required.");
        }
        LocalDate today = LocalDate.now(clock.withZone(NEPAL_ZONE));
        if (invoiceDate.isAfter(today)) {
            throw new IllegalArgumentException(
                    "Future-dated invoices are not allowed under Nepal IRD rules: invoice date ("
                            + invoiceDate + ") cannot be after today (" + today + ", Asia/Kathmandu).");
        }

        // 3. Within active fiscal year bounds
        if (fy != null) {
            LocalDate fyStart = fy.getStartDateAd();
            LocalDate fyEnd = fy.getEndDateAd();
            if ((fyStart != null && invoiceDate.isBefore(fyStart))
                    || (fyEnd != null && invoiceDate.isAfter(fyEnd))) {
                throw new IllegalArgumentException(
                        "Invoice date (" + invoiceDate + ") is outside active fiscal year "
                                + fy.getCode() + " bounds (" + fyStart + " to " + fyEnd + ").");
            }
        }

        Company company = (companyId != null && companyRepository != null)
                ? companyRepository.findById(companyId).orElse(null)
                : null;

        // 4. On or after Books Start Date
        if (company != null && company.getBooksStartDate() != null
                && invoiceDate.isBefore(company.getBooksStartDate())) {
            throw new IllegalArgumentException(
                    "Invoice date (" + invoiceDate + ") cannot be earlier than the company's Books Start Date ("
                            + company.getBooksStartDate() + ").");
        }

        // 5. Strictly after Books Lock Date
        if (company != null && company.getBooksLockDate() != null
                && !invoiceDate.isAfter(company.getBooksLockDate())) {
            throw new IllegalStateException(
                    "Invoice date (" + invoiceDate + ") is locked: it must be strictly after the company's Books Lock Date ("
                            + company.getBooksLockDate() + ").");
        }

        // 6. Chronological sequence against latest ISSUED invoice in same company/branch/fiscal year
        if (checkChronologicalSequence) {
            LocalDate maxIssued = (companyId != null && invoiceRepository != null)
                    ? invoiceRepository.findMaxIssuedInvoiceDate(companyId, branchId, fiscalYearId).orElse(null)
                    : null;
            if (maxIssued != null && invoiceDate.isBefore(maxIssued)) {
                throw new IllegalStateException(
                        "Chronological order violation: Invoice date (" + invoiceDate
                                + ") cannot be earlier than the latest issued invoice date ("
                                + maxIssued + ") in this branch and fiscal year.");
            }
        }
    }

    public InvoiceDateConstraintsResponse getConstraints(Long tenantId, Long companyId, Long branchId, Long fiscalYearId) {
        LocalDate today = LocalDate.now(clock.withZone(NEPAL_ZONE));
        CompanyFiscalYear fy = resolveFiscalYear(tenantId, companyId, fiscalYearId);
        Company company = (companyId != null && companyRepository != null)
                ? companyRepository.findById(companyId).orElse(null)
                : null;
        LocalDate lastIssued = (companyId != null && invoiceRepository != null)
                ? invoiceRepository.findMaxIssuedInvoiceDate(companyId, branchId, fiscalYearId).orElse(null)
                : null;

        LocalDate fyStart = fy != null ? fy.getStartDateAd() : null;
        LocalDate fyEnd = fy != null ? fy.getEndDateAd() : null;
        LocalDate booksStart = company != null ? company.getBooksStartDate() : null;
        LocalDate booksLock = company != null ? company.getBooksLockDate() : null;
        LocalDate afterLock = booksLock != null ? booksLock.plusDays(1) : null;

        LocalDate minDate = Stream.of(fyStart, booksStart, afterLock, lastIssued)
                .filter(Objects::nonNull)
                .max(LocalDate::compareTo)
                .orElse(null);

        LocalDate maxDate = (fyEnd != null && fyEnd.isBefore(today)) ? fyEnd : today;

        return new InvoiceDateConstraintsResponse(
                today,
                fyStart,
                fyEnd,
                fy != null && fy.isLocked(),
                fy != null ? fy.getCode() : null,
                booksStart,
                booksLock,
                lastIssued,
                minDate,
                maxDate
        );
    }

    private CompanyFiscalYear resolveFiscalYear(Long tenantId, Long companyId, Long fiscalYearId) {
        if (fiscalYearRepository == null || companyId == null) {
            return null;
        }
        if (fiscalYearId != null && fiscalYearId > 0) {
            if (tenantId != null) {
                return fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId)
                        .orElse(null);
            }
            return fiscalYearRepository.findById(fiscalYearId).orElse(null);
        }
        if (tenantId != null) {
            return fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId)
                    .stream()
                    .filter(CompanyFiscalYear::isActive)
                    .findFirst()
                    .orElse(null);
        }
        return null;
    }
}
