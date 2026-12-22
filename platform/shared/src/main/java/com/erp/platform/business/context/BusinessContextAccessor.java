package com.erp.platform.business.context;

import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.common.tenancy.FiscalYearContext;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.security.authentication.AuthenticatedUser;
import com.erp.platform.security.context.BusinessContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;

/**
 * Shared business context accessor used by all business modules (procurement,
 * sales, pos, inventory, ...).
 *
 * <p>This is the single canonical implementation. Business modules must depend on
 * {@code :libraries:common-business-context} and inject this class instead of
 * defining their own copy. Keeping one implementation guarantees that tenant,
 * company, fiscal-year and user resolution behave identically across modules.
 */
@Component
public class BusinessContextAccessor {

    private FiscalYearContextResolver fiscalYearContextResolver;

    @Autowired(required = false)
    public void setFiscalYearContextResolver(FiscalYearContextResolver fiscalYearContextResolver) {
        this.fiscalYearContextResolver = fiscalYearContextResolver;
    }

    public Long getTenantId() {
        String tenantId = TenantContext.getTenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalStateException(
                    "Tenant context not available: request is missing a valid access token");
        }
        return Long.parseLong(tenantId);
    }

    public Long getCompanyId() {
        return BusinessContext.requireCompanyId();
    }

    public Long findCompanyId() {
        return BusinessContext.getCompanyId();
    }

    public Long getFiscalYearId() {
        Long requested = BusinessContext.getFiscalYearId();
        Long resolved = resolveFiscalYearId(requested, false);
        if (resolved != null) {
            return resolved;
        }
        return BusinessContext.requireFiscalYearId();
    }

    public Long findFiscalYearId() {
        Long requested = BusinessContext.getFiscalYearId();
        return resolveFiscalYearId(requested, true);
    }

    public Long findReadFiscalYearId() {
        Long requested = BusinessContext.getFiscalYearId();
        return resolveFiscalYearId(requested, false);
    }

    public Long resolveReadFiscalYearId(Long requestedFiscalYearId) {
        if (requestedFiscalYearId != null) {
            if (requestedFiscalYearId <= 0) {
                throw FiscalYearOperationException.invalidId(String.valueOf(requestedFiscalYearId));
            }
            return resolveFiscalYearId(requestedFiscalYearId, false);
        }
        return findReadFiscalYearId();
    }

    /**
     * Verifies that the selected/resolved fiscal year and optional transaction date
     * are not inside a locked fiscal year. Reads the request-scoped {@link FiscalYearContext}
     * snapshot first to avoid duplicate queries during HTTP requests.
     */
    public void assertFiscalYearWritable(Long fiscalYearId, LocalDate transactionDate) {
        Long tenantId = findTenantId();
        Long companyId = findCompanyId();
        if (tenantId == null || companyId == null) {
            return;
        }
        FiscalYearContext.FiscalYearSnapshot snapshot = FiscalYearContext.getSnapshot();
        if (snapshot != null && snapshot.matchesScope(tenantId, companyId)) {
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
            return;
        }
        if (fiscalYearContextResolver != null) {
            fiscalYearContextResolver.assertFiscalYearWritable(tenantId, companyId, fiscalYearId, transactionDate);
        }
    }

    /**
     * Resolves the active fiscal year ID, rejects {@code null} / missing fiscal year context,
     * and verifies it is unlocked for {@code transactionDate}.
     */
    public Long requireWritableFiscalYearId(LocalDate transactionDate) {
        return resolveWritableFiscalYear(this, transactionDate);
    }

    /**
     * Canonical static helper usable with both real Spring {@link BusinessContextAccessor} beans
     * and mocked instances in unit tests (which only need to stub {@link #findFiscalYearId()}).
     */
    public static Long resolveWritableFiscalYear(BusinessContextAccessor context, LocalDate transactionDate) {
        if (context == null) {
            throw FiscalYearOperationException.missingContext();
        }
        Long fiscalYearId = context.findFiscalYearId();
        if (fiscalYearId == null || fiscalYearId <= 0) {
            throw FiscalYearOperationException.missingContext();
        }
        context.assertFiscalYearWritable(fiscalYearId, transactionDate);
        return fiscalYearId;
    }

    private Long resolveFiscalYearId(Long requestedFiscalYearId, boolean requireActive) {
        Long tenantId = findTenantId();
        Long companyId = findCompanyId();
        if (tenantId == null || companyId == null) {
            return requestedFiscalYearId;
        }
        FiscalYearContext.FiscalYearSnapshot snapshot = FiscalYearContext.getSnapshot();
        if (snapshot != null && snapshot.matchesScope(tenantId, companyId)) {
            if (!snapshot.companyHasFiscalYears()) {
                if (requestedFiscalYearId != null) {
                    throw FiscalYearOperationException.unauthorizedAccess(
                            "Fiscal year " + requestedFiscalYearId + " does not belong to company " + companyId
                                    + " (no fiscal years configured).");
                }
                return null;
            }
            if (requestedFiscalYearId != null && !snapshot.requestedOwned()) {
                throw FiscalYearOperationException.unauthorizedAccess(
                        "Fiscal year " + requestedFiscalYearId + " does not belong to company " + companyId + ".");
            }
            if (!requireActive && snapshot.requestedOwned() && snapshot.requestedFiscalYearId() != null) {
                return snapshot.requestedFiscalYearId();
            }
            if (snapshot.activeFiscalYearId() != null) {
                return snapshot.activeFiscalYearId();
            }
            if (!requireActive || (snapshot.requestedOwned() && !snapshot.requestedLocked())) {
                return snapshot.requestedFiscalYearId();
            }
            return null;
        }
        if (fiscalYearContextResolver == null) {
            return requestedFiscalYearId;
        }
        return fiscalYearContextResolver.resolveFiscalYearId(tenantId, companyId, requestedFiscalYearId, requireActive);
    }

    private Long findTenantId() {
        String tenantId = TenantContext.getTenantId();
        if (tenantId == null || tenantId.isBlank()) {
            tenantId = RequestContext.getTenantId();
        }
        if (tenantId == null || tenantId.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(tenantId.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public String getUserId() {
        return RequestContext.getUserId();
    }

    public String getCurrentUserFullName() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AuthenticatedUser user)) {
            return null;
        }
        return user.getFullName();
    }

    public Set<String> getCurrentUserRoles() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AuthenticatedUser user)) {
            return Set.of();
        }
        var roles = user.getRoles();
        return roles == null ? Set.of() : Set.copyOf(roles);
    }

    public boolean hasPermission(String permission) {
        if (permission == null || permission.isBlank()) {
            return false;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AuthenticatedUser user)) {
            return false;
        }
        if (user.hasAnyRole("SUPER_ADMIN", "TENANT_ADMIN", "OWNER")) {
            return true;
        }
        return user.hasPermission(permission);
    }

    public boolean hasRole(String role) {
        if (role == null || role.isBlank()) {
            return false;
        }
        return getCurrentUserRoles().contains(role);
    }

    public boolean isAnyAdmin() {
        Set<String> roles = getCurrentUserRoles();
        return roles.contains("SUPER_ADMIN")
                || roles.contains("TENANT_ADMIN")
                || roles.contains("OWNER")
                || roles.contains("ADMIN");
    }
}
