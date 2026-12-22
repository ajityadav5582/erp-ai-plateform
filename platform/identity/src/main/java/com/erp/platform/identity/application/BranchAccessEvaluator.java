package com.erp.platform.identity.application;

import com.erp.platform.common.context.RequestContext;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.BranchStatus;
import com.erp.platform.identity.domain.Role;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.RoleRepository;
import com.erp.platform.identity.infrastructure.persistence.UserBranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserRoleRepository;
import com.erp.platform.security.authentication.AuthenticatedUser;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Evaluates whether the current user has access to a given branch within the
 * active tenant and company scope.
 *
 * <p>Access is granted when:
 * <ul>
 *   <li>The user holds {@code ROLE_OWNER}, {@code ROLE_SUPER_ADMIN}, or an
 *       active {@code ROLE_TENANT_ADMIN} role (checked via {@code user_roles}
 *       with {@code active = true AND revoked_at IS NULL}) for the tenant</li>
 *   <li>The user has a {@code user_branches} row linking them to the branch
 *       within the same tenant and company</li>
 * </ul>
 *
 * <p>For {@code TENANT_ADMIN} users the {@code user_branches} assignment check
 * is bypassed, but branch ownership ({@code branchRepository} lookup by
 * {@code tenantId + companyId + id}) is always enforced so cross-company or
 * cross-tenant branch IDs are rejected with 403.
 *
 * @since 1.0.0
 */
@Component
public class BranchAccessEvaluator {

    public BranchAccessEvaluator(UserBranchRepository userBranchRepository) {
        this(userBranchRepository, null, null, null);
    }

    public BranchAccessEvaluator(UserBranchRepository userBranchRepository,
                                 BranchRepository branchRepository) {
        this(userBranchRepository, branchRepository, null, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public BranchAccessEvaluator(UserBranchRepository userBranchRepository,
                                 BranchRepository branchRepository,
                                 RoleRepository roleRepository,
                                 UserRoleRepository userRoleRepository) {
        this.userBranchRepository = userBranchRepository;
        this.branchRepository = branchRepository;
        this.roleRepository = roleRepository;
        this.userRoleRepository = userRoleRepository;
    }

    private final UserBranchRepository userBranchRepository;
    private final BranchRepository branchRepository;
    private final RoleRepository roleRepository;
    private final UserRoleRepository userRoleRepository;

    /**
     * Verifies the current user can access the given branch.
     *
     * <p>This is the request-selection path (called by {@code BranchFilter} for the
     * {@code X-Branch-Id} header). An INACTIVE branch is rejected here so it cannot
     * be selected for normal operations. Record-level validation (for example
     * reading a historical record whose branch is now inactive) uses the other
     * overloads and is not affected.
     *
     * @param request   the current HTTP request (for correlation info)
     * @param branchId  the branch id to verify access for
     * @throws UnauthorizedBranchAccessException if the user has no access to the branch
     */
    public void verifyAccess(HttpServletRequest request, Long branchId) {
        Long tenantId = resolveTenantId(request);
        Long companyId = resolveCompanyId(request);
        Long userId = resolveUserId();
        verifyAccess(tenantId, companyId, userId, branchId, true);
    }

    /**
     * Verifies access to a branch using the supplied scope. This overload is
     * intended for request-body or service-layer branch ids, which must be
     * validated against the same tenant/company/user context as header values.
     *
     * <p>Does not reject INACTIVE branches, so historical records whose branch is
     * now inactive remain readable through authorized paths.
     *
     * @param tenantId  the active tenant id
     * @param companyId the active company id
     * @param userId    the authenticated user id
     * @param branchId  the branch id to verify
     */
    public void verifyAccess(Long tenantId, Long companyId, Long userId, Long branchId) {
        verifyAccess(tenantId, companyId, userId, branchId, false);
    }

    /**
     * Shared verification.
     *
     * @param requireActive when true, an INACTIVE branch is rejected (selection path)
     */
    private void verifyAccess(Long tenantId, Long companyId, Long userId, Long branchId, boolean requireActive) {
        if (tenantId == null || companyId == null || userId == null || branchId == null) {
            throw new UnauthorizedBranchAccessException(
                    "Cannot verify branch access without tenant, company, user, and branch context");
        }

        // Branch ownership is always validated first, even for users with
        // company-wide access, so nonexistent or cross-company branches cannot
        // be accessed by guessing an id.
        if (branchRepository != null) {
            Branch branch = branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, branchId)
                    .orElseThrow(() -> new UnauthorizedBranchAccessException(
                            "Branch " + branchId + " does not belong to company " + companyId));
            if (requireActive && branch.getStatus() == BranchStatus.INACTIVE) {
                throw new UnauthorizedBranchAccessException(
                        "Branch " + branchId + " is inactive");
            }
        }

        if (hasAllAccess(userId)) {
            return;
        }

        boolean hasAssignment = userBranchRepository.existsByTenantIdAndCompanyIdAndUserIdAndBranchId(
                tenantId, companyId, userId, branchId);
        if (!hasAssignment) {
            throw new UnauthorizedBranchAccessException(
                    "User " + userId + " is not assigned to branch " + branchId +
                    " within company " + companyId);
        }
    }

    /**
     * Convenience method for service-layer validation of a request-body branch id.
     *
     * @param branchId the branch id supplied by the caller
     */
    public void verifyBranchAccess(Long branchId) {
        Long tenantId = resolveTenantId(null);
        Long companyId = resolveCompanyId(null);
        Long userId = resolveUserId();
        verifyAccess(tenantId, companyId, userId, branchId);
    }

    /**
     * Convenience method for service-layer validation of a branch id when the
     * tenant and company are already known.
     *
     * @param tenantId  the active tenant id
     * @param companyId the active company id
     * @param branchId  the branch id to verify
     */
    public void verifyBranchAccess(Long tenantId, Long companyId, Long branchId) {
        Long userId = resolveUserId();
        verifyAccess(tenantId, companyId, userId, branchId);
    }

    /**
     * Validates that a branch belongs to the given tenant and company. This is
     * intended for trusted system/background processing where an interactive
     * user assignment is not available.
     *
     * @param tenantId  the tenant id
     * @param companyId the company id
     * @param branchId  the branch id to validate
     */
    public void verifyBranchOwnership(Long tenantId, Long companyId, Long branchId) {
        if (branchId == null || branchRepository == null) {
            return;
        }
        branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, branchId)
                .orElseThrow(() -> new UnauthorizedBranchAccessException(
                        "Branch " + branchId + " does not belong to company " + companyId));
    }

    /**
     * Returns true when the current authenticated caller holds a tenant/platform-wide
     * branch bypass role ({@code ROLE_OWNER}, {@code ROLE_SUPER_ADMIN}, or an active
     * {@code ROLE_TENANT_ADMIN} checked via {@code user_roles}).
     */
    public boolean hasAllBranchAccess() {
        return hasAllAccess(resolveUserId());
    }

    /**
     * Returns true when the user holds an active {@code ROLE_TENANT_ADMIN} assignment
     * in {@code user_roles} ({@code active = true AND revoked_at IS NULL}) for the
     * given tenant. This is the database-backed check that complements the JWT
     * authority check in {@link #hasAllAccess}.
     */
    public boolean isTenantAdmin(Long userId, Long tenantId) {
        if (userId == null || tenantId == null || roleRepository == null || userRoleRepository == null) {
            return false;
        }
        Role tenantAdminRole = roleRepository.findByTenantIdAndRoleCode(tenantId, "TENANT_ADMIN")
                .orElse(null);
        if (tenantAdminRole == null) {
            return false;
        }
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        return userRoleRepository.existsActiveByUserIdAndTenantIdAndRoleId(
                userId, tenantId, tenantAdminRole.getId(), now);
    }

    /**
     * Resolves the set of branch IDs the current user is assigned to within
     * the active tenant and company.
     */
    public java.util.Set<Long> resolveAllowedBranchIds() {
        Long tenantId = resolveTenantId(null);
        Long companyId = resolveCompanyId(null);
        Long userId = resolveUserId();
        if (tenantId == null || companyId == null || userId == null || userBranchRepository == null) {
            return java.util.Set.of();
        }
        return userBranchRepository.findByTenantIdAndUserId(tenantId, userId).stream()
                .filter(ub -> companyId.equals(ub.getCompanyId()))
                .map(com.erp.platform.identity.domain.UserBranch::getBranchId)
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    /**
     * Returns true when the user holds a company-wide bypass role that grants
     * access to every branch within the active company.
     *
     * <p>Only {@code ROLE_OWNER}, {@code ROLE_TENANT_ADMIN} (the tenant owner
     * administrator role seeded by onboarding), and {@code ROLE_SUPER_ADMIN}
     * bypass the {@code user_branches} assignment check. No other role or
     * permission grants all-branch access.
     *
     * <p>This check is intentionally evaluated <strong>after</strong> branch
     * ownership and active-company validation in {@link #verifyAccess}: a
     * cross-company or cross-tenant branch id is rejected before this method is
     * reached, so the bypass can never widen access beyond the active company.
     *
     * @param userId the user id (unused; authorities come from the security context)
     * @return true when the user holds {@code ROLE_OWNER}, {@code ROLE_TENANT_ADMIN}, or {@code ROLE_SUPER_ADMIN}
     */
    private boolean hasAllAccess(Long userId) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        Long tenantId = resolveTenantId(null);
        if (auth != null) {
            for (var authority : auth.getAuthorities()) {
                String permission = authority.getAuthority();
                if ("ROLE_SUPER_ADMIN".equals(permission)
                        || "ROLE_OWNER".equals(permission)
                        || "ROLE_TENANT_ADMIN".equals(permission)) {
                    return true;
                }
            }
        }
        // Database-backed fallback: check user_roles for active TENANT_ADMIN.
        if (tenantId != null && isTenantAdmin(userId, tenantId)) {
            return true;
        }
        return false;
    }

    private Long resolveTenantId(HttpServletRequest request) {
        String tenantId = RequestContext.getTenantId();
        return tenantId != null ? Long.parseLong(tenantId) : null;
    }

    private Long resolveCompanyId(HttpServletRequest request) {
        String companyId = RequestContext.getCompanyId();
        return companyId != null ? Long.parseLong(companyId) : null;
    }

    private Long resolveUserId() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser principal) {
            String userId = principal.getUserId();
            if (userId != null) {
                try {
                    return Long.parseLong(userId);
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
        }
        return null;
    }
}