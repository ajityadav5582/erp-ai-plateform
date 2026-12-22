package com.erp.platform.identity.application;

import com.erp.platform.business.context.FiscalYearContextResolver;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.common.tenancy.FiscalYearContext;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * Canonical {@link FiscalYearContextResolver} backed by {@link CompanyFiscalYearRepository}
 * and request-scoped {@link FiscalYearContext} snapshots.
 *
 * <p>When {@code FiscalYearFilter} has already loaded the snapshot for the current HTTP
 * request, resolution and lock validation read directly from {@link FiscalYearContext}
 * with zero redundant database queries.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class IdentityFiscalYearContextResolver implements FiscalYearContextResolver {

    private final CompanyFiscalYearRepository fiscalYearRepository;

    /**
     * Loads and builds an immutable {@link FiscalYearContext.FiscalYearSnapshot} once per HTTP request.
     */
    public FiscalYearContext.FiscalYearSnapshot loadSnapshot(Long tenantId, Long companyId, Long requestedFiscalYearId) {
        List<CompanyFiscalYear> companyYears =
                fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
        if (companyYears == null || companyYears.isEmpty()) {
            return new FiscalYearContext.FiscalYearSnapshot(
                    tenantId, companyId, false,
                    requestedFiscalYearId, false, false, false,
                    null, null, null, false, List.of()
            );
        }

        CompanyFiscalYear primaryActive = companyYears.stream()
                .filter(fy -> fy.isActive() && !fy.isLocked())
                .findFirst()
                .orElseGet(() -> companyYears.stream()
                        .filter(CompanyFiscalYear::isActive)
                        .findFirst()
                        .orElse(null));

        CompanyFiscalYear requested = requestedFiscalYearId == null
                ? null
                : companyYears.stream()
                        .filter(fy -> requestedFiscalYearId.equals(fy.getId()))
                        .findFirst()
                        .orElse(null);

        List<FiscalYearContext.LockedPeriod> lockedPeriods = companyYears.stream()
                .filter(CompanyFiscalYear::isLocked)
                .map(fy -> new FiscalYearContext.LockedPeriod(
                        fy.getId(), fy.getCode(), fy.getName(), fy.getStartDateAd(), fy.getEndDateAd()))
                .toList();

        List<FiscalYearContext.FiscalYearPeriod> periods = companyYears.stream()
                .map(fy -> new FiscalYearContext.FiscalYearPeriod(
                        fy.getId(), fy.getCode(), fy.getName(),
                        fy.getStartDateAd(), fy.getEndDateAd(), fy.isLocked()))
                .toList();

        return new FiscalYearContext.FiscalYearSnapshot(
                tenantId,
                companyId,
                true,
                requested != null ? requested.getId() : requestedFiscalYearId,
                requested != null,
                requested != null && requested.isActive(),
                requested != null && requested.isLocked(),
                primaryActive != null ? primaryActive.getId() : null,
                primaryActive != null ? primaryActive.getCode() : null,
                primaryActive != null ? primaryActive.getName() : null,
                primaryActive != null && primaryActive.isLocked(),
                lockedPeriods,
                periods
        );
    }

    @Override
    public Long resolveFiscalYearId(Long tenantId, Long companyId, Long requestedFiscalYearId, boolean requireActive) {
        if (tenantId == null || companyId == null) {
            return requestedFiscalYearId;
        }

        FiscalYearContext.FiscalYearSnapshot existing = FiscalYearContext.getSnapshot();
        FiscalYearContext.FiscalYearSnapshot snapshot =
                (existing != null && existing.matchesScope(tenantId, companyId)
                        && (requestedFiscalYearId == null
                            || java.util.Objects.equals(requestedFiscalYearId, existing.requestedFiscalYearId())))
                        ? existing
                        : loadSnapshot(tenantId, companyId, requestedFiscalYearId);

        if (!snapshot.companyHasFiscalYears()) {
            if (requestedFiscalYearId != null) {
                throw FiscalYearOperationException.unauthorizedAccess(
                        "Fiscal year " + requestedFiscalYearId + " does not belong to company " + companyId
                                + " (no fiscal years configured).");
            }
            return null;
        }

        if (requestedFiscalYearId == null) {
            return snapshot.activeFiscalYearId();
        }

        if (!snapshot.requestedOwned()) {
            throw FiscalYearOperationException.unauthorizedAccess(
                    "Fiscal year " + requestedFiscalYearId + " does not belong to company " + companyId + ".");
        }

        if (!requireActive) {
            return snapshot.requestedFiscalYearId();
        }

        if (snapshot.activeFiscalYearId() != null) {
            if (!snapshot.activeFiscalYearId().equals(requestedFiscalYearId)) {
                log.warn("Overriding stale/inactive X-Fiscal-Year-Id={} with active fiscalYearId={} for tenant={} company={}",
                        requestedFiscalYearId, snapshot.activeFiscalYearId(), tenantId, companyId);
            }
            return snapshot.activeFiscalYearId();
        }

        if (snapshot.requestedLocked()) {
            log.warn("Ignoring locked X-Fiscal-Year-Id={} with no active fiscal year for tenant={} company={}",
                    requestedFiscalYearId, tenantId, companyId);
            return null;
        }
        return snapshot.requestedFiscalYearId();
    }

    @Override
    public void assertFiscalYearWritable(Long tenantId, Long companyId, Long fiscalYearId, LocalDate transactionDate) {
        if (tenantId == null || companyId == null) {
            return;
        }
        FiscalYearContext.FiscalYearSnapshot existing = FiscalYearContext.getSnapshot();
        FiscalYearContext.FiscalYearSnapshot snapshot =
                (existing != null && existing.matchesScope(tenantId, companyId))
                        ? existing
                        : loadSnapshot(tenantId, companyId, fiscalYearId);

        FiscalYearContext.LockedPeriod locked = snapshot.findLockedPeriod(fiscalYearId, transactionDate);
        if (locked != null) {
            throw FiscalYearOperationException.locked(
                    "Cannot post into locked fiscal year: " + locked.code() + " (" + locked.name() + ")");
        }

        LocalDate effectiveDate = transactionDate != null
                ? transactionDate
                : LocalDate.now(ZoneId.of("Asia/Kathmandu"));
        FiscalYearContext.FiscalYearPeriod outOfRange = snapshot.findOutOfRangePeriod(fiscalYearId, effectiveDate);
        if (outOfRange != null) {
            throw FiscalYearOperationException.outOfRange(
                    "Transaction date " + effectiveDate + " (Asia/Kathmandu) is outside fiscal year "
                            + outOfRange.code() + " [" + outOfRange.startDateAd() + " to " + outOfRange.endDateAd() + "].");
        }
    }
}
