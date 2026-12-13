package com.erp.platform.common.tenancy;

import java.time.LocalDate;
import java.util.List;

/**
 * Request-scoped ThreadLocal holding the validated fiscal year context snapshot
 * resolved once per HTTP request by {@code FiscalYearFilter}.
 *
 * <p>Mirrors {@link BranchContext}: services and {@code BusinessContextAccessor}
 * read this snapshot directly without re-querying {@code company_fiscal_years} on
 * every service call. Outside of HTTP filter boundaries (async tasks, tests,
 * domain-event listeners), callers fall back cleanly to repository resolution.
 */
public final class FiscalYearContext {

    private static final ThreadLocal<FiscalYearSnapshot> CURRENT_SNAPSHOT = new ThreadLocal<>();

    /**
     * Immutable summary of a locked fiscal period belonging to the active company,
     * used to prevent backdating transactions into locked historical fiscal years.
     */
    public record LockedPeriod(
            Long id,
            String code,
            String name,
            LocalDate startDateAd,
            LocalDate endDateAd
    ) {
        public boolean containsDate(LocalDate date) {
            if (date == null || startDateAd == null || endDateAd == null) {
                return false;
            }
            return !date.isBefore(startDateAd) && !date.isAfter(endDateAd);
        }
    }

    /**
     * Immutable per-request fiscal year resolution snapshot populated by {@code FiscalYearFilter}.
     */
    public record FiscalYearSnapshot(
            Long tenantId,
            Long companyId,
            boolean companyHasFiscalYears,
            Long requestedFiscalYearId,
            boolean requestedOwned,
            boolean requestedActive,
            boolean requestedLocked,
            Long activeFiscalYearId,
            String activeCode,
            String activeName,
            boolean activeLocked,
            List<LockedPeriod> lockedPeriods
    ) {
        public FiscalYearSnapshot {
            lockedPeriods = lockedPeriods == null ? List.of() : List.copyOf(lockedPeriods);
        }

        public boolean matchesScope(Long tenantId, Long companyId) {
            return tenantId != null && companyId != null
                    && tenantId.equals(this.tenantId)
                    && companyId.equals(this.companyId);
        }

        public LockedPeriod findLockedPeriod(Long fiscalYearId, LocalDate transactionDate) {
            if (fiscalYearId != null) {
                for (LockedPeriod period : lockedPeriods) {
                    if (fiscalYearId.equals(period.id())) {
                        return period;
                    }
                }
            }
            if (transactionDate != null) {
                for (LockedPeriod period : lockedPeriods) {
                    if (period.containsDate(transactionDate)) {
                        return period;
                    }
                }
            }
            return null;
        }
    }

    private FiscalYearContext() {
    }

    public static void setSnapshot(FiscalYearSnapshot snapshot) {
        if (snapshot == null) {
            CURRENT_SNAPSHOT.remove();
        } else {
            CURRENT_SNAPSHOT.set(snapshot);
        }
    }

    public static FiscalYearSnapshot getSnapshot() {
        return CURRENT_SNAPSHOT.get();
    }

    public static Long getActiveFiscalYearId() {
        FiscalYearSnapshot snapshot = CURRENT_SNAPSHOT.get();
        return snapshot != null ? snapshot.activeFiscalYearId() : null;
    }

    public static void clear() {
        CURRENT_SNAPSHOT.remove();
    }
}
