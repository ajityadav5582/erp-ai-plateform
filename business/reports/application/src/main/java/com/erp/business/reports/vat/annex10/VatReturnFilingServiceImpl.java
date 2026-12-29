package com.erp.business.reports.vat.annex10;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.nepali.date.BsCalendarData;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.shared.pos.PosLockDatePreCheckPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * Manages statutory monthly VAT return filings and forward-only advancement of
 * {@code companies.books_lock_date} to the filed Bikram Sambat month end.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class VatReturnFilingServiceImpl implements VatReturnFilingService {

    private final VatReturnRepository vatReturnRepository;
    private final CompanyRepository companyRepository;
    private final CompanyFiscalYearRepository companyFiscalYearRepository;
    private final BusinessContextAccessor context;

    @Autowired(required = false)
    private PosLockDatePreCheckPort posLockDatePreCheckPort;

    public void setPosLockDatePreCheckPort(PosLockDatePreCheckPort posLockDatePreCheckPort) {
        this.posLockDatePreCheckPort = posLockDatePreCheckPort;
    }

    @Override
    @Transactional(readOnly = true)
    public List<VatReturnFilingResponse> listFiledReturns(Long tenantId, Long companyId, Long fiscalYearId) {
        LocalDate companyLockDate = companyRepository.findById(companyId)
                .map(Company::getBooksLockDate)
                .orElse(null);

        List<VatReturn> records = fiscalYearId != null
                ? vatReturnRepository.findByTenantIdAndCompanyIdAndFiscalYearIdOrderByBsYearDescBsMonthDesc(
                        tenantId, companyId, fiscalYearId)
                : vatReturnRepository.findByTenantIdAndCompanyIdOrderByBsYearDescBsMonthDesc(
                        tenantId, companyId);

        return records.stream()
                .map(record -> VatReturnFilingResponse.from(record, companyLockDate))
                .toList();
    }

    @Override
    @Transactional
    public VatReturnFilingResponse recordFiledReturn(Long tenantId, Long companyId, RecordVatReturnRequest request) {
        if (context == null || !context.isAnyAdmin()) {
            throw new AccessDeniedException(
                    "Only authorized administrators (ADMIN, OWNER, TENANT_ADMIN, SUPER_ADMIN) may record filed VAT returns.");
        }

        if (request == null || request.bsYear() == null || request.bsMonth() == null) {
            throw new IllegalArgumentException("BS year and BS month are required.");
        }
        if (request.submissionNumber() == null || request.submissionNumber().isBlank()) {
            throw new IllegalArgumentException("IRD submission number is required.");
        }
        if (request.filedDate() == null) {
            throw new IllegalArgumentException("Filed date is required.");
        }

        int bsYear = request.bsYear();
        int bsMonth = request.bsMonth();
        LocalDate periodStartDate = NepaliDate.of(bsYear, bsMonth, 1).toAdDate();
        int daysInMonth = BsCalendarData.daysInMonth(bsYear, bsMonth);
        LocalDate periodEndDate = NepaliDate.of(bsYear, bsMonth, daysInMonth).toAdDate();

        Long resolvedFyId = resolveFiscalYearId(tenantId, companyId, request.fiscalYearId());

        // Lock the parent Company row FIRST (SELECT ... FOR UPDATE) before inserting vat_returns
        // so concurrent VAT filings or manual books_lock_date updates serialize cleanly without deadlocks.
        Company company = companyRepository.findByIdForUpdate(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Company " + companyId + " not found"));
        if (!tenantId.equals(company.getTenantId())) {
            throw new AccessDeniedException("Company does not belong to current tenant");
        }

        if (vatReturnRepository.existsByTenantIdAndCompanyIdAndBsYearAndBsMonth(tenantId, companyId, bsYear, bsMonth)) {
            throw new ConflictException(
                    "VAT return for BS " + bsYear + "-" + String.format("%02d", bsMonth) + " has already been recorded.");
        }

        LocalDate currentLockDate = company.getBooksLockDate();
        boolean advancingLockDate = currentLockDate == null || periodEndDate.isAfter(currentLockDate);
        if (advancingLockDate && posLockDatePreCheckPort != null) {
            long blockingJobs = posLockDatePreCheckPort.countBlockingJobsUpToDate(tenantId, companyId, periodEndDate);
            if (blockingJobs > 0) {
                throw new ConflictException(
                        "Cannot advance Books Lock Date to " + periodEndDate + ": " + blockingJobs
                                + " POS integration job(s) are still PENDING or FAILED on or before this date. Resolve or retry them first.");
            }
        }

        BigDecimal outputVat = (request.outputVat() != null ? request.outputVat() : BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal inputVat = (request.inputVat() != null ? request.inputVat() : BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal netVat = (request.netVatPayable() != null
                ? request.netVatPayable()
                : outputVat.subtract(inputVat))
                .setScale(2, RoundingMode.HALF_UP);

        VatReturn entity = VatReturn.builder()
                .tenantId(tenantId)
                .companyId(companyId)
                .fiscalYearId(resolvedFyId)
                .bsYear(bsYear)
                .bsMonth(bsMonth)
                .periodStartDate(periodStartDate)
                .periodEndDate(periodEndDate)
                .submissionNumber(request.submissionNumber().trim())
                .filedDate(request.filedDate())
                .outputVat(outputVat)
                .inputVat(inputVat)
                .netVatPayable(netVat)
                .notes(request.notes() != null && !request.notes().isBlank() ? request.notes().trim() : null)
                .filedBy(resolveUserId())
                .build();

        VatReturn saved;
        try {
            saved = vatReturnRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException(
                    "VAT return for BS " + bsYear + "-" + String.format("%02d", bsMonth) + " has already been recorded.");
        }

        // Forward-only monotonic advancement: advance books_lock_date (and books_closed_up_to)
        // only when currently null or strictly earlier than the filed BS month end.
        if (advancingLockDate) {
            company.updateBooksLockDate(periodEndDate);
            company = companyRepository.save(company);
        }

        log.info("COMPLIANCE AUDIT: Filed VAT return companyId={}, tenantId={}, bs={}-{}, periodEnd={}, submissionNo={}, companyBooksLockDate={}",
                companyId, tenantId, bsYear, bsMonth, periodEndDate, saved.getSubmissionNumber(), company.getBooksLockDate());

        return VatReturnFilingResponse.from(saved, company.getBooksLockDate());
    }

    private Long resolveFiscalYearId(Long tenantId, Long companyId, Long requestedFyId) {
        if (requestedFyId != null && requestedFyId > 0) {
            return requestedFyId;
        }
        Long fromContext = context != null ? context.findReadFiscalYearId() : null;
        if (fromContext != null && fromContext > 0) {
            return fromContext;
        }
        if (companyFiscalYearRepository != null) {
            List<CompanyFiscalYear> years = companyFiscalYearRepository
                    .findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
            return years.stream()
                    .filter(CompanyFiscalYear::isActive)
                    .findFirst()
                    .or(() -> years.stream().findFirst())
                    .map(CompanyFiscalYear::getId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Fiscal year is required to record a VAT return."));
        }
        throw new IllegalArgumentException("Fiscal year is required to record a VAT return.");
    }

    private Long resolveUserId() {
        String raw = context != null ? context.getUserId() : null;
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
