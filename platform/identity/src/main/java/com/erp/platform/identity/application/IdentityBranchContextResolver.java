package com.erp.platform.identity.application;

import com.erp.platform.business.context.BranchContextResolver;
import com.erp.platform.business.context.BranchReadFilter;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.BranchStatus;
import com.erp.platform.identity.domain.UserBranch;
import com.erp.platform.identity.domain.exception.BranchOperationException;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserBranchRepository;
import com.erp.platform.security.authentication.AuthenticatedUser;
import com.erp.platform.security.context.BusinessContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Canonical {@link BranchContextResolver} backed by {@link BranchRepository},
 * {@link UserBranchRepository}, and request-scoped {@link BranchContext.BranchSnapshot}s.
 *
 * <p>When {@code BranchFilter} has already loaded the snapshot for the current HTTP
 * request, resolution and Head Office checks read directly from {@link BranchContext}
 * with zero redundant database queries.
 */
@Component
@Slf4j
public class IdentityBranchContextResolver implements BranchContextResolver {

    private static final String HEAD_OFFICE_CODE = "HO";

    private final BranchRepository branchRepository;
    private final UserBranchRepository userBranchRepository;
    private final BranchAccessEvaluator branchAccessEvaluator;

    public IdentityBranchContextResolver(
            BranchRepository branchRepository,
            UserBranchRepository userBranchRepository) {
        this(branchRepository, userBranchRepository, new BranchAccessEvaluator(userBranchRepository, branchRepository));
    }

    @Autowired
    public IdentityBranchContextResolver(
            BranchRepository branchRepository,
            UserBranchRepository userBranchRepository,
            BranchAccessEvaluator branchAccessEvaluator) {
        this.branchRepository = branchRepository;
        this.userBranchRepository = userBranchRepository;
        this.branchAccessEvaluator = branchAccessEvaluator;
    }

    /**
     * Loads and resolves the immutable {@link BranchContext.BranchSnapshot} once per HTTP request.
     *
     * <ul>
     *   <li>No {@code companyId} (onboarding before company creation): returns empty snapshot without throwing.</li>
     *   <li>Tenant Admin / Owner / Super Admin: validates {@code requestedBranchId} belongs to {@code companyId};
     *       if omitted (or discarded as stale on bootstrap GET), resolves to the company's Head Office branch.</li>
     *   <li>Non-tenant-admin: validates {@code requestedBranchId} is in {@code user_branches} for that company;
     *       if omitted (or discarded as stale on bootstrap GET), defaults to the primary assigned active branch.</li>
     * </ul>
     */
    public BranchContext.BranchSnapshot loadSnapshot(
            Long tenantId,
            Long companyId,
            Long userId,
            Long requestedBranchId,
            boolean bootstrapRead) {
        if (tenantId == null || companyId == null) {
            return BranchContext.BranchSnapshot.empty(tenantId);
        }

        List<Branch> companyBranches = branchRepository.findByTenantIdAndCompanyId(tenantId, companyId);
        if (companyBranches == null) {
            companyBranches = List.of();
        }
        Long headOfficeBranchId = findHeadOfficeBranchId(companyBranches);
        boolean allBranchesAllowed = hasAllBranchAccess(tenantId, userId);

        Map<Long, Branch> branchesById = companyBranches.stream()
                .filter(b -> b.getId() != null)
                .collect(Collectors.toMap(Branch::getId, b -> b, (first, second) -> first));

        if (allBranchesAllowed) {
            Set<Long> activeCompanyBranchIds = companyBranches.stream()
                    .filter(b -> b.getId() != null && b.getStatus() == BranchStatus.ACTIVE)
                    .map(Branch::getId)
                    .collect(Collectors.toUnmodifiableSet());

            Long selectedBranchId;
            boolean requestedOwned;
            if (requestedBranchId != null) {
                Branch requested = branchesById.get(requestedBranchId);
                if (requested != null && requested.getStatus() == BranchStatus.ACTIVE) {
                    selectedBranchId = requestedBranchId;
                    requestedOwned = true;
                } else if (!bootstrapRead) {
                    if (requested == null) {
                        throw new UnauthorizedBranchAccessException(
                                "Branch " + requestedBranchId + " does not belong to company " + companyId);
                    }
                    throw new UnauthorizedBranchAccessException(
                            "Branch " + requestedBranchId + " is inactive");
                } else {
                    log.debug("Ignoring stale/invalid X-Branch-Id={} on bootstrap GET for companyId={}, falling back to HO={}",
                            requestedBranchId, companyId, headOfficeBranchId);
                    selectedBranchId = headOfficeBranchId;
                    requestedOwned = false;
                }
            } else {
                selectedBranchId = headOfficeBranchId;
                requestedOwned = false;
            }

            boolean selectedHeadOffice = selectedBranchId != null && selectedBranchId.equals(headOfficeBranchId);
            return new BranchContext.BranchSnapshot(
                    tenantId,
                    companyId,
                    headOfficeBranchId,
                    selectedBranchId,
                    selectedHeadOffice,
                    requestedOwned,
                    activeCompanyBranchIds,
                    true
            );
        }

        if (userId == null) {
            if (requestedBranchId != null && !bootstrapRead) {
                throw new UnauthorizedBranchAccessException(
                        "Cannot verify branch access without user context");
            }
            return new BranchContext.BranchSnapshot(
                    tenantId,
                    companyId,
                    headOfficeBranchId,
                    null,
                    false,
                    false,
                    Set.of(),
                    false
            );
        }

        List<UserBranch> companyAssignments = userBranchRepository == null
                ? List.of()
                : userBranchRepository.findByTenantIdAndUserId(tenantId, userId).stream()
                        .filter(ub -> companyId.equals(ub.getCompanyId()) && ub.getBranchId() != null)
                        .toList();

        Set<Long> assignedBranchIds = companyAssignments.stream()
                .map(UserBranch::getBranchId)
                .filter(branchesById::containsKey)
                .collect(Collectors.toUnmodifiableSet());

        Long primaryActiveBranchId = companyAssignments.stream()
                .filter(UserBranch::isPrimary)
                .map(UserBranch::getBranchId)
                .filter(id -> {
                    Branch branch = branchesById.get(id);
                    return branch != null && branch.getStatus() == BranchStatus.ACTIVE;
                })
                .findFirst()
                .orElse(null);

        Long selectedBranchId;
        boolean requestedOwned;
        if (requestedBranchId != null) {
            Branch requested = branchesById.get(requestedBranchId);
            if (requested == null) {
                if (!bootstrapRead) {
                    throw new UnauthorizedBranchAccessException(
                            "Branch " + requestedBranchId + " does not belong to company " + companyId);
                }
                selectedBranchId = primaryActiveBranchId;
                requestedOwned = false;
            } else if (requested.getStatus() == BranchStatus.INACTIVE) {
                if (!bootstrapRead) {
                    throw new UnauthorizedBranchAccessException(
                            "Branch " + requestedBranchId + " is inactive");
                }
                selectedBranchId = primaryActiveBranchId;
                requestedOwned = false;
            } else if (!assignedBranchIds.contains(requestedBranchId)) {
                if (!bootstrapRead) {
                    throw new UnauthorizedBranchAccessException(
                            "User " + userId + " is not assigned to branch " + requestedBranchId
                                    + " within company " + companyId);
                }
                selectedBranchId = primaryActiveBranchId;
                requestedOwned = false;
            } else {
                selectedBranchId = requestedBranchId;
                requestedOwned = true;
            }
        } else {
            selectedBranchId = primaryActiveBranchId;
            requestedOwned = false;
        }

        boolean selectedHeadOffice = selectedBranchId != null && selectedBranchId.equals(headOfficeBranchId);
        return new BranchContext.BranchSnapshot(
                tenantId,
                companyId,
                headOfficeBranchId,
                selectedBranchId,
                selectedHeadOffice,
                requestedOwned,
                assignedBranchIds,
                false
        );
    }

    @Override
    public Long resolveWritableBranchId(Long companyId, Long candidateBranchId) {
        Long tenantId = resolveTenantId();
        Long effectiveCompanyId = companyId != null ? companyId : BusinessContext.getCompanyId();
        BranchContext.BranchSnapshot snapshot = BranchContext.getSnapshot();
        boolean matchingSnapshot = snapshot != null && snapshot.matchesScope(tenantId, effectiveCompanyId);

        if (candidateBranchId != null) {
            if (candidateBranchId <= 0) {
                throw new BranchOperationException(
                        HttpStatus.BAD_REQUEST,
                        "BRANCH_ID_INVALID",
                        "Branch id must be a positive number",
                        null);
            }
            if (matchingSnapshot) {
                if (!snapshot.allBranchesAllowed() && !snapshot.allowedBranchIds().contains(candidateBranchId)) {
                    throw new UnauthorizedBranchAccessException(
                            "User is not assigned to branch " + candidateBranchId + " within company " + effectiveCompanyId);
                }
                if (snapshot.allowedBranchIds().contains(candidateBranchId)) {
                    return candidateBranchId;
                }
            }
            validateBranchAccessible(tenantId, effectiveCompanyId, candidateBranchId, true);
            return candidateBranchId;
        }

        if (matchingSnapshot) {
            if (snapshot.selectedBranchId() != null) {
                return snapshot.selectedBranchId();
            }
            if (snapshot.headOfficeBranchId() != null
                    && (snapshot.allBranchesAllowed()
                        || snapshot.allowedBranchIds().contains(snapshot.headOfficeBranchId())
                        || resolveUserId() == null)) {
                return snapshot.headOfficeBranchId();
            }
            throw new MissingBranchContextException();
        }

        if (Objects.equals(effectiveCompanyId, BusinessContext.getCompanyId())) {
            Long selected = BranchContext.getBranchId();
            if (selected != null && selected > 0) {
                return selected;
            }
        }

        Long hoId = resolveHeadOfficeBranchId(tenantId, effectiveCompanyId);
        if (hoId != null) {
            Long userId = resolveUserId();
            if (userId != null && !hasAllBranchAccess(tenantId, userId)) {
                boolean assigned = userBranchRepository != null
                        && userBranchRepository.existsByTenantIdAndCompanyIdAndUserIdAndBranchId(
                                tenantId, effectiveCompanyId, userId, hoId);
                if (!assigned) {
                    throw new MissingBranchContextException();
                }
            }
            return hoId;
        }

        throw new MissingBranchContextException();
    }

    @Override
    public Long resolveHeadOfficeBranchId(Long tenantId, Long companyId) {
        Long effectiveTenantId = tenantId != null ? tenantId : resolveTenantId();
        Long effectiveCompanyId = companyId != null ? companyId : BusinessContext.getCompanyId();
        if (effectiveCompanyId == null) {
            return null;
        }
        if (effectiveTenantId == null) {
            // Internal/async path (e.g., domain event listener) with no TenantContext or user session.
            if (resolveUserId() != null) {
                return null;
            }
            return findHeadOfficeBranchId(branchRepository.findByCompanyId(effectiveCompanyId));
        }
        BranchContext.BranchSnapshot snapshot = BranchContext.getSnapshot();
        if (snapshot != null && snapshot.matchesScope(effectiveTenantId, effectiveCompanyId)) {
            return snapshot.headOfficeBranchId();
        }
        List<Branch> branches = branchRepository.findByTenantIdAndCompanyId(effectiveTenantId, effectiveCompanyId);
        Long hoId = findHeadOfficeBranchId(branches);
        if (hoId != null) {
            return hoId;
        }
        return branchRepository.findByTenantIdAndCompanyIdAndIsHeadOfficeTrue(effectiveTenantId, effectiveCompanyId)
                .map(Branch::getId)
                .or(() -> branchRepository.findByTenantIdAndCompanyIdAndBranchCode(
                                effectiveTenantId, effectiveCompanyId, HEAD_OFFICE_CODE)
                        .map(Branch::getId))
                .orElse(null);
    }

    @Override
    public boolean isHeadOfficeBranch(Long tenantId, Long companyId, Long branchId) {
        if (branchId == null || branchId <= 0) {
            return false;
        }
        Long effectiveTenantId = tenantId != null ? tenantId : resolveTenantId();
        Long effectiveCompanyId = companyId != null ? companyId : BusinessContext.getCompanyId();
        if (effectiveTenantId == null || effectiveCompanyId == null) {
            return false;
        }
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
        Long hoId = resolveHeadOfficeBranchId(effectiveTenantId, effectiveCompanyId);
        return hoId != null && hoId.equals(branchId);
    }

    @Override
    public Long resolveSequenceBranchId(Long companyId, Long candidateBranchId, boolean allowGlobal) {
        Long effectiveCompanyId = companyId != null ? companyId : BusinessContext.getCompanyId();
        if (candidateBranchId != null) {
            if (candidateBranchId == 0L) {
                if (allowGlobal) {
                    return 0L;
                }
                throw new BranchOperationException(
                        HttpStatus.BAD_REQUEST,
                        "BRANCH_ID_INVALID",
                        "Branch-scoped sequence cannot use branchId 0",
                        null);
            }
            if (candidateBranchId < 0) {
                throw new BranchOperationException(
                        HttpStatus.BAD_REQUEST,
                        "BRANCH_ID_INVALID",
                        "Branch id must be a positive number",
                        null);
            }
            return resolveWritableBranchId(effectiveCompanyId, candidateBranchId);
        }

        try {
            return resolveWritableBranchId(effectiveCompanyId, null);
        } catch (MissingBranchContextException ex) {
            if (allowGlobal) {
                return 0L;
            }
            throw ex;
        }
    }

    @Override
    public BranchReadFilter resolveReadScope(Long requestedBranchId, boolean consolidated) {
        Long tenantId = resolveTenantId();
        Long companyId = BusinessContext.getCompanyId();
        Long userId = resolveUserId();

        BranchContext.BranchSnapshot snapshot = BranchContext.getSnapshot();
        if ((snapshot == null || (tenantId != null && companyId != null && !snapshot.matchesScope(tenantId, companyId)))
                && tenantId != null && companyId != null) {
            snapshot = loadSnapshot(tenantId, companyId, userId, null, true);
        }

        boolean allBranchesAllowed = snapshot != null
                ? snapshot.allBranchesAllowed()
                : hasAllBranchAccess(tenantId, userId);

        if (consolidated) {
            if (!allBranchesAllowed) {
                throw new UnauthorizedBranchAccessException(
                        "Company-wide consolidated view requires Head Office / company-wide admin privileges");
            }
            return BranchReadFilter.allBranches(true);
        }

        if (requestedBranchId != null) {
            if (requestedBranchId <= 0) {
                throw new BranchOperationException(
                        HttpStatus.BAD_REQUEST,
                        "BRANCH_ID_INVALID",
                        "Branch id must be a positive number",
                        null);
            }
            if (snapshot != null
                    && snapshot.requestedOwned()
                    && snapshot.selectedBranchId() != null
                    && !snapshot.selectedBranchId().equals(requestedBranchId)) {
                throw new UnauthorizedBranchAccessException(
                        "Branch " + requestedBranchId + " does not match selected branch " + snapshot.selectedBranchId());
            }
            if (snapshot != null && snapshot.matchesScope(tenantId, companyId)) {
                if (!snapshot.allBranchesAllowed() && !snapshot.allowedBranchIds().contains(requestedBranchId)) {
                    throw new UnauthorizedBranchAccessException(
                            "User is not assigned to branch " + requestedBranchId + " within company " + companyId);
                }
                if (snapshot.allBranchesAllowed() && !snapshot.allowedBranchIds().contains(requestedBranchId)) {
                    validateBranchAccessible(tenantId, companyId, requestedBranchId, false);
                }
            } else if (tenantId != null && companyId != null) {
                validateBranchAccessible(tenantId, companyId, requestedBranchId, false);
            }
            boolean isHo = isHeadOfficeBranch(tenantId, companyId, requestedBranchId);
            return BranchReadFilter.singleBranch(requestedBranchId, isHo);
        }

        Long selected = snapshot != null ? snapshot.selectedBranchId() : BranchContext.getBranchId();
        if (selected != null) {
            boolean isHo = snapshot != null
                    ? snapshot.selectedHeadOffice()
                    : isHeadOfficeBranch(tenantId, companyId, selected);
            return BranchReadFilter.singleBranch(selected, isHo);
        }

        if (allBranchesAllowed) {
            return BranchReadFilter.allBranches(true);
        }

        throw new MissingBranchContextException();
    }

    private void validateBranchAccessible(Long tenantId, Long companyId, Long branchId, boolean requireActive) {
        Long userId = resolveUserId();
        if (tenantId == null && companyId != null && userId == null) {
            Branch branch = branchRepository.findByCompanyIdAndId(companyId, branchId)
                    .orElseThrow(() -> new UnauthorizedBranchAccessException(
                            "Branch " + branchId + " does not belong to company " + companyId));
            if (requireActive && branch.getStatus() == BranchStatus.INACTIVE) {
                throw new UnauthorizedBranchAccessException(
                        "Branch " + branchId + " is inactive");
            }
            return;
        }
        if (tenantId == null || companyId == null) {
            throw new UnauthorizedBranchAccessException(
                    "Cannot verify branch access without tenant and company context");
        }
        Branch branch = branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, branchId)
                .orElseThrow(() -> new UnauthorizedBranchAccessException(
                        "Branch " + branchId + " does not belong to company " + companyId));
        if (requireActive && branch.getStatus() == BranchStatus.INACTIVE) {
            throw new UnauthorizedBranchAccessException(
                    "Branch " + branchId + " is inactive");
        }
        if (userId != null && !hasAllBranchAccess(tenantId, userId)) {
            boolean assigned = userBranchRepository != null
                    && userBranchRepository.existsByTenantIdAndCompanyIdAndUserIdAndBranchId(
                            tenantId, companyId, userId, branchId);
            if (!assigned) {
                throw new UnauthorizedBranchAccessException(
                        "User " + userId + " is not assigned to branch " + branchId
                                + " within company " + companyId);
            }
        }
    }

    private static Long findHeadOfficeBranchId(List<Branch> branches) {
        if (branches == null || branches.isEmpty()) {
            return null;
        }
        return branches.stream()
                .filter(b -> b.getId() != null && b.isHeadOffice() && b.getStatus() == BranchStatus.ACTIVE)
                .map(Branch::getId)
                .findFirst()
                .or(() -> branches.stream()
                        .filter(b -> b.getId() != null && b.isHeadOffice())
                        .map(Branch::getId)
                        .findFirst())
                .or(() -> branches.stream()
                        .filter(b -> b.getId() != null
                                && HEAD_OFFICE_CODE.equalsIgnoreCase(b.getBranchCode())
                                && b.getStatus() == BranchStatus.ACTIVE)
                        .map(Branch::getId)
                        .findFirst())
                .or(() -> branches.stream()
                        .filter(b -> b.getId() != null && HEAD_OFFICE_CODE.equalsIgnoreCase(b.getBranchCode()))
                        .map(Branch::getId)
                        .findFirst())
                .orElse(null);
    }

    private boolean hasAllBranchAccess(Long tenantId, Long userId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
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
        return tenantId != null
                && userId != null
                && branchAccessEvaluator != null
                && branchAccessEvaluator.isTenantAdmin(userId, tenantId);
    }

    private Long resolveTenantId() {
        String raw = TenantContext.getTenantId();
        if (raw == null || raw.isBlank()) {
            raw = RequestContext.getTenantId();
        }
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Long resolveUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser principal) {
            String userId = principal.getUserId();
            if (userId != null) {
                try {
                    return Long.valueOf(userId.trim());
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
        }
        String rawUserId = RequestContext.getUserId();
        if (rawUserId != null && !rawUserId.isBlank()) {
            try {
                return Long.valueOf(rawUserId.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }
}
