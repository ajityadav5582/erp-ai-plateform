package com.erp.business.fuel.application;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.identity.application.FiscalYearScopeGuard;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;

@Component
@RequiredArgsConstructor
public class FuelFiscalYearSupport {

    public static final ZoneId NEPAL_ZONE = ZoneId.of("Asia/Kathmandu");

    private final CompanyFiscalYearRepository fiscalYearRepository;
    private final BusinessContextAccessor businessContext;
    private final FiscalYearScopeGuard fiscalYearScopeGuard;

    /**
     * Resolves the company fiscal year covering {@code transactionDate} (defaulting to today in
     * {@code Asia/Kathmandu}), enforcing that the date falls within {@code [startDateAd, endDateAd]}
     * and that the resolved fiscal year is not closed/locked.
     */
    public CompanyFiscalYear resolveWritableFiscalYear(Long tenantId, Long companyId, LocalDate transactionDate) {
        LocalDate txDate = transactionDate != null ? transactionDate : LocalDate.now(NEPAL_ZONE);
        List<CompanyFiscalYear> years =
                fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
        if (years == null || years.isEmpty()) {
            throw FiscalYearOperationException.missingContext();
        }

        Long requestedFyId = businessContext.findFiscalYearId();
        CompanyFiscalYear resolved = null;

        if (requestedFyId != null) {
            CompanyFiscalYear requested = years.stream()
                    .filter(fy -> requestedFyId.equals(fy.getId()))
                    .findFirst()
                    .orElseThrow(() -> FiscalYearOperationException.unauthorizedAccess(
                            "Fiscal year " + requestedFyId + " does not belong to company " + companyId + "."));
            if (!requested.isDateWithinFiscalPeriod(txDate)) {
                throw new FiscalYearOperationException(
                        HttpStatus.BAD_REQUEST,
                        "FISCAL_YEAR_OUT_OF_RANGE",
                        "Transaction date " + txDate + " falls outside the selected fiscal year "
                                + requested.getCode() + " [" + requested.getStartDateAd()
                                + " .. " + requested.getEndDateAd() + "]."
                );
            }
            resolved = requested;
        } else {
            resolved = years.stream()
                    .filter(fy -> fy.isDateWithinFiscalPeriod(txDate))
                    .sorted(Comparator.comparing(CompanyFiscalYear::isActive).reversed()
                            .thenComparing(CompanyFiscalYear::getId, Comparator.reverseOrder()))
                    .findFirst()
                    .orElse(null);
        }

        if (resolved == null) {
            throw new FiscalYearOperationException(
                    HttpStatus.BAD_REQUEST,
                    "FISCAL_YEAR_OUT_OF_RANGE",
                    "Transaction date " + txDate + " does not fall within any configured fiscal year for this company."
            );
        }

        assertWritable(resolved, txDate);
        fiscalYearScopeGuard.assertFiscalYearWritable(resolved.getId(), txDate);
        return resolved;
    }

    /**
     * Validates that an existing fuel operational record's fiscal year is still open/unlocked and covers {@code txDate}.
     */
    public CompanyFiscalYear assertFiscalYearWritable(Long tenantId, Long companyId, Long fiscalYearId, LocalDate txDate) {
        if (fiscalYearId == null) {
            throw FiscalYearOperationException.missingContext();
        }
        CompanyFiscalYear fy = fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId)
                .orElseThrow(() -> new EntityNotFoundException("Fiscal year not found: " + fiscalYearId));
        LocalDate effectiveDate = txDate != null ? txDate : LocalDate.now(NEPAL_ZONE);
        assertWritable(fy, effectiveDate);
        fiscalYearScopeGuard.assertFiscalYearWritable(fy.getId(), effectiveDate);
        return fy;
    }

    /**
     * Resolves a readable fiscal year for fuel reports (accepts historical/locked years belonging
     * to the company, defaulting to the company's active fiscal year).
     */
    public CompanyFiscalYear resolveReadableFiscalYear(Long tenantId, Long companyId, Long explicitFiscalYearId) {
        if (explicitFiscalYearId != null) {
            if (explicitFiscalYearId <= 0) {
                throw FiscalYearOperationException.invalidId(String.valueOf(explicitFiscalYearId));
            }
            return fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, explicitFiscalYearId)
                    .orElseThrow(() -> FiscalYearOperationException.unauthorizedAccess(
                            "Fiscal year " + explicitFiscalYearId + " does not belong to active company."));
        }
        Long contextFyId = fiscalYearScopeGuard.resolveReadFiscalYearId();
        if (contextFyId != null) {
            CompanyFiscalYear contextFy = fiscalYearRepository
                    .findByTenantIdAndCompanyIdAndId(tenantId, companyId, contextFyId)
                    .orElse(null);
            if (contextFy != null) {
                return contextFy;
            }
        }
        List<CompanyFiscalYear> years =
                fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
        if (years == null || years.isEmpty()) {
            return null;
        }
        return years.stream()
                .filter(fy -> fy.isActive() && !fy.isLocked())
                .findFirst()
                .orElseGet(() -> years.stream()
                        .filter(CompanyFiscalYear::isActive)
                        .findFirst()
                        .orElse(years.get(0)));
    }

    public static String formatFiscalCodeTag(CompanyFiscalYear fy) {
        if (fy == null || fy.getCode() == null || fy.getCode().isBlank()) {
            return "FY";
        }
        String clean = fy.getCode().trim().replaceAll("\s+", "");
        return clean.length() > 16 ? clean.substring(0, 16) : clean;
    }

    private void assertWritable(CompanyFiscalYear fy, LocalDate txDate) {
        if (fy.isLocked()) {
            throw FiscalYearOperationException.locked(
                    "Cannot post fuel transaction into closed/locked fiscal year: " + fy.getCode() + " (" + fy.getName() + ")");
        }
        if (!fy.isDateWithinFiscalPeriod(txDate)) {
            throw new FiscalYearOperationException(
                    HttpStatus.BAD_REQUEST,
                    "FISCAL_YEAR_OUT_OF_RANGE",
                    "Transaction date " + txDate + " is outside fiscal year " + fy.getCode()
                            + " bounds [" + fy.getStartDateAd() + " .. " + fy.getEndDateAd() + "]."
            );
        }
    }
}
