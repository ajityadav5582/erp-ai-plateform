package com.erp.platform.business.context;

import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.common.exception.ForbiddenException;
import com.erp.platform.common.tenancy.BranchContext;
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
    private BranchContextResolver branchContextResolver;

    @Autowired(required = false)
    public void setFiscalYearContextResolver(FiscalYearContextResolver fiscalYearContextResolver) {
        this.fiscalYearContextResolver = fiscalYearContextResolver;
    }

    @Autowired(required = false)
    public void setBranchContextResolver(BranchContextResolver branchContextResolver) {
        this.branchContextResolver = branchContextResolver;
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

    /**
     * Resolves a writable branch ID for {@code companyId}, validating {@code candidateBranchId > 0}
     * belongs to {@code companyId} or falling back to {@code selectedBranchId -> headOfficeBranchId}.
     */
    public Long resolveWritableBranchId(Long companyId, Long candidateBranchId) {
        Long effectiveCompanyId = companyId != null ? companyId : findCompanyId();
        if (branchContextResolver != null) {
            return branchContextResolver.resolveWritableBranchId(effectiveCompanyId, candidateBranchId);
        }
        if (candidateBranchId != null) {
            if (candidateBranchId <= 0) {
                throw new IllegalArgumentException("Branch id must be a positive number: " + candidateBranchId);
            }
            return candidateBranchId;
        }
        Long tenantId = findTenantId();
        BranchContext.BranchSnapshot snapshot = BranchContext.getSnapshot();
        if (snapshot != null && snapshot.matchesScope(tenantId, effectiveCompanyId)) {
            if (snapshot.selectedBranchId() != null) {
                return snapshot.selectedBranchId();
            }
            if (snapshot.headOfficeBranchId() != null && snapshot.isAuthorizedFor(snapshot.headOfficeBranchId())) {
                return snapshot.headOfficeBranchId();
            }
        }
        Long branchId = BranchContext.getBranchId();
        if (branchId != null && branchId > 0) {
            return branchId;
        }
        throw new IllegalStateException("Branch context is missing; set X-Branch-Id header");
    }

    /**
     * Resolves the Head Office branch ID for {@code (tenantId, companyId)}, reading the cached
     * {@link BranchContext.BranchSnapshot} first when matching the active scope.
     */
    public Long resolveHeadOfficeBranchId(Long tenantId, Long companyId) {
        Long effectiveTenantId = tenantId != null ? tenantId : findTenantId();
        Long effectiveCompanyId = companyId != null ? companyId : findCompanyId();
        BranchContext.BranchSnapshot snapshot = BranchContext.getSnapshot();
        if (snapshot != null && snapshot.matchesScope(effectiveTenantId, effectiveCompanyId)) {
            return snapshot.headOfficeBranchId();
        }
        if (branchContextResolver != null) {
            return branchContextResolver.resolveHeadOfficeBranchId(effectiveTenantId, effectiveCompanyId);
        }
        return null;
    }

    /**
     * Returns {@code true} when {@code branchId} is the Head Office branch for {@code (tenantId, companyId)},
     * using the cached {@link BranchContext.BranchSnapshot} when matching the active scope.
     */
    public boolean isHeadOfficeBranch(Long tenantId, Long companyId, Long branchId) {
        if (branchId == null || branchId <= 0) {
            return false;
        }
        Long effectiveTenantId = tenantId != null ? tenantId : findTenantId();
        Long effectiveCompanyId = companyId != null ? companyId : findCompanyId();
        BranchContext.BranchSnapshot snapshot = BranchContext.getSnapshot();
        if (snapshot != null && snapshot.matchesScope(effectiveTenantId, effectiveCompanyId)) {
            if (snapshot.headOfficeBranchId() != null) {
                return branchId.equals(snapshot.headOfficeBranchId());
            }
            if (branchId.equals(snapshot.selectedBranchId())) {
                return snapshot.selectedHeadOffice();
            }
            return false;
        }
        if (branchContextResolver != null) {
            return branchContextResolver.isHeadOfficeBranch(effectiveTenantId, effectiveCompanyId, branchId);
        }
        return false;
    }

    /**
     * Resolves the branch ID for document sequence allocation without ever coercing
     * branch-scoped sequences ({@code allowGlobal == false}) to {@code 0L}.
     */
    public Long resolveSequenceBranchId(Long companyId, Long candidateBranchId, boolean allowGlobal) {
        Long effectiveCompanyId = companyId != null ? companyId : findCompanyId();
        if (branchContextResolver != null) {
            return branchContextResolver.resolveSequenceBranchId(effectiveCompanyId, candidateBranchId, allowGlobal);
        }
        if (candidateBranchId != null) {
            if (candidateBranchId == 0L) {
                if (allowGlobal) {
                    return 0L;
                }
                throw new IllegalStateException("Branch-scoped sequence cannot use branchId 0");
            }
            if (candidateBranchId < 0) {
                throw new IllegalArgumentException("Branch id must be a positive number: " + candidateBranchId);
            }
            return candidateBranchId;
        }
        Long tenantId = findTenantId();
        BranchContext.BranchSnapshot snapshot = BranchContext.getSnapshot();
        if (snapshot != null && snapshot.matchesScope(tenantId, effectiveCompanyId)) {
            if (snapshot.selectedBranchId() != null) {
                return snapshot.selectedBranchId();
            }
            if (snapshot.headOfficeBranchId() != null && snapshot.isAuthorizedFor(snapshot.headOfficeBranchId())) {
                return snapshot.headOfficeBranchId();
            }
        }
        Long branchId = BranchContext.getBranchId();
        if (branchId != null && branchId > 0) {
            return branchId;
        }
        if (allowGlobal) {
            return 0L;
        }
        throw new IllegalStateException("Branch context is missing; cannot resolve branch-scoped sequence");
    }

    /**
     * Resolves the explicit {@link BranchReadFilter} for queries and reports.
     */
    public BranchReadFilter resolveReadScope(Long requestedBranchId, boolean consolidated) {
        if (branchContextResolver != null) {
            return branchContextResolver.resolveReadScope(requestedBranchId, consolidated);
        }
        BranchContext.BranchSnapshot snapshot = BranchContext.getSnapshot();
        BranchContext.BranchScope scope = BranchContext.getScope();
        boolean allBranchesAllowed = snapshot != null
                ? snapshot.allBranchesAllowed()
                : (scope != null && scope.allBranchesAllowed());
        if (consolidated) {
            if (!allBranchesAllowed) {
                throw new ForbiddenException(
                        "Company-wide consolidated view requires Head Office / company-wide admin privileges");
            }
            return BranchReadFilter.allBranches(true);
        }
        Long selected = snapshot != null ? snapshot.selectedBranchId() : BranchContext.getBranchId();
        if (requestedBranchId != null) {
            if (requestedBranchId <= 0) {
                throw new IllegalArgumentException("Branch id must be a positive number: " + requestedBranchId);
            }
            boolean explicitSelection = snapshot != null ? snapshot.requestedOwned() : selected != null;
            if (explicitSelection && selected != null && !selected.equals(requestedBranchId)) {
                throw new ForbiddenException(
                        "Branch " + requestedBranchId + " does not match selected branch " + selected);
            }
            if (snapshot != null && !snapshot.isAuthorizedFor(requestedBranchId)) {
                throw new ForbiddenException("User is not authorized to access branch " + requestedBranchId);
            }
            if (snapshot == null && scope != null && !scope.isAuthorizedFor(requestedBranchId)) {
                throw new ForbiddenException("User is not authorized to access branch " + requestedBranchId);
            }
            boolean isHo = snapshot != null
                    && snapshot.headOfficeBranchId() != null
                    && requestedBranchId.equals(snapshot.headOfficeBranchId());
            return BranchReadFilter.singleBranch(requestedBranchId, isHo);
        }
        if (selected != null) {
            boolean isHo = snapshot != null && snapshot.selectedHeadOffice();
            return BranchReadFilter.singleBranch(selected, isHo);
        }
        if (allBranchesAllowed) {
            return BranchReadFilter.allBranches(true);
        }
        throw new IllegalStateException("Branch context is missing; set X-Branch-Id header");
    }
}
