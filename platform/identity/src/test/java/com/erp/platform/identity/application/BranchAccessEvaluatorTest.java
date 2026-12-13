package com.erp.platform.identity.application;

import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserBranchRepository;
import com.erp.platform.security.authentication.AuthenticatedUser;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BranchAccessEvaluatorTest {

    @Mock
    private UserBranchRepository userBranchRepository;

    @Mock
    private BranchRepository branchRepository;

    @InjectMocks
    private BranchAccessEvaluator evaluator;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        RequestContext.setTenantId(null);
        RequestContext.setCompanyId(null);
        RequestContext.setUserId(null);
        BranchContext.clear();
    }

    private void setupSecurityContext() {
        setupSecurityContextWithAuthorities("1");
    }

    private void setupSecurityContextWithAuthorities(String userId, String... authorities) {
        AuthenticatedUser principal = mock(AuthenticatedUser.class);
        when(principal.getUserId()).thenReturn(userId);
        Authentication authentication = mock(Authentication.class);
        when(authentication.getPrincipal()).thenReturn(principal);
        java.util.List<org.springframework.security.core.authority.SimpleGrantedAuthority> granted =
                java.util.Arrays.stream(authorities)
                        .map(org.springframework.security.core.authority.SimpleGrantedAuthority::new)
                        .toList();
        org.mockito.Mockito.doReturn(granted).when(authentication).getAuthorities();
        SecurityContext context = mock(SecurityContext.class);
        when(context.getAuthentication()).thenReturn(authentication);
        SecurityContextHolder.setContext(context);
    }

    @Test
    @DisplayName("verifyAccess rejects when no assignment exists")
    void rejectsMissingAssignment() {
        setupSecurityContext();
        RequestContext.setTenantId("1");
        RequestContext.setCompanyId("100");
        HttpServletRequest request = mock(HttpServletRequest.class);

        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 100L, 5L))
                .thenReturn(java.util.Optional.of(Branch.create(1L, 100L, "B5", "Branch 5")));
        when(userBranchRepository.existsByTenantIdAndCompanyIdAndUserIdAndBranchId(1L, 100L, 1L, 5L))
                .thenReturn(false);

        assertThatThrownBy(() -> evaluator.verifyAccess(request, 5L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    @DisplayName("verifyAccess uses company-scoped assignment check")
    void rejectsCrossCompanyAssignment() {
        setupSecurityContext();
        RequestContext.setTenantId("1");
        RequestContext.setCompanyId("100");
        HttpServletRequest request = mock(HttpServletRequest.class);

        // Tenant-only assignment exists, but company-scoped check returns false.
        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 100L, 5L))
                .thenReturn(java.util.Optional.empty());

        assertThatThrownBy(() -> evaluator.verifyAccess(request, 5L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    @DisplayName("verifyAccess allows when company-scoped assignment exists")
    void allowsCompanyScopedAssignment() {
        setupSecurityContext();
        RequestContext.setTenantId("1");
        RequestContext.setCompanyId("100");
        HttpServletRequest request = mock(HttpServletRequest.class);

        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 100L, 5L))
                .thenReturn(java.util.Optional.of(Branch.create(1L, 100L, "B5", "Branch 5")));
        when(userBranchRepository.existsByTenantIdAndCompanyIdAndUserIdAndBranchId(1L, 100L, 1L, 5L))
                .thenReturn(true);

        evaluator.verifyAccess(request, 5L);
    }

    @Test
    @DisplayName("verifyAccess rejects selecting an INACTIVE branch")
    void rejectsInactiveBranch() {
        setupSecurityContext();
        RequestContext.setTenantId("1");
        RequestContext.setCompanyId("100");
        HttpServletRequest request = mock(HttpServletRequest.class);

        Branch inactive = Branch.create(1L, 100L, "B5", "Branch 5");
        inactive.deactivate();
        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 100L, 5L))
                .thenReturn(java.util.Optional.of(inactive));

        assertThatThrownBy(() -> evaluator.verifyAccess(request, 5L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    @DisplayName("verifyAccess rejects an unassigned branch in a single-branch company")
    void rejectsUnassignedBranchSingleBranchCompany() {
        setupSecurityContext();
        RequestContext.setTenantId("1");
        RequestContext.setCompanyId("100");
        HttpServletRequest request = mock(HttpServletRequest.class);

        // The company's only branch (HO) exists and is active, but the user has no assignment.
        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 100L, 5L))
                .thenReturn(java.util.Optional.of(Branch.create(1L, 100L, "HO", "Head Office")));
        when(userBranchRepository.existsByTenantIdAndCompanyIdAndUserIdAndBranchId(1L, 100L, 1L, 5L))
                .thenReturn(false);

        assertThatThrownBy(() -> evaluator.verifyAccess(request, 5L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    @DisplayName("verifyAccess allows an explicitly assigned second user in a single-branch company")
    void allowsSecondAssignedUserSingleBranchCompany() {
        setupSecurityContext();
        RequestContext.setTenantId("1");
        RequestContext.setCompanyId("100");
        HttpServletRequest request = mock(HttpServletRequest.class);

        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 100L, 5L))
                .thenReturn(java.util.Optional.of(Branch.create(1L, 100L, "HO", "Head Office")));
        when(userBranchRepository.existsByTenantIdAndCompanyIdAndUserIdAndBranchId(1L, 100L, 1L, 5L))
                .thenReturn(true);

        evaluator.verifyAccess(request, 5L);
    }

    @Test
    @DisplayName("record-level validation still allows a historical INACTIVE branch")
    void recordLevelAllowsInactiveBranch() {
        setupSecurityContext();
        RequestContext.setTenantId("1");
        RequestContext.setCompanyId("100");

        Branch inactive = Branch.create(1L, 100L, "B5", "Branch 5");
        inactive.deactivate();
        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 100L, 5L))
                .thenReturn(java.util.Optional.of(inactive));
        when(userBranchRepository.existsByTenantIdAndCompanyIdAndUserIdAndBranchId(1L, 100L, 1L, 5L))
                .thenReturn(true);

        // Service-layer overload (no request) must not reject inactive branches.
        evaluator.verifyAccess(1L, 100L, 1L, 5L);
    }

    @Test
    @DisplayName("ROLE_OWNER can access any ACTIVE branch in the active company without assignment")
    void ownerCanAccessActiveBranchInCompany() {
        setupSecurityContextWithAuthorities("1", "ROLE_OWNER");
        RequestContext.setTenantId("1");
        RequestContext.setCompanyId("100");
        HttpServletRequest request = mock(HttpServletRequest.class);

        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 100L, 5L))
                .thenReturn(java.util.Optional.of(Branch.create(1L, 100L, "B5", "Branch 5")));

        evaluator.verifyAccess(request, 5L);
    }

    @Test
    @DisplayName("ROLE_SUPER_ADMIN can access any ACTIVE branch in the active company without assignment")
    void superAdminCanAccessActiveBranchInCompany() {
        setupSecurityContextWithAuthorities("1", "ROLE_SUPER_ADMIN");
        RequestContext.setTenantId("1");
        RequestContext.setCompanyId("100");
        HttpServletRequest request = mock(HttpServletRequest.class);

        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 100L, 5L))
                .thenReturn(java.util.Optional.of(Branch.create(1L, 100L, "B5", "Branch 5")));

        evaluator.verifyAccess(request, 5L);
    }

    @Test
    @DisplayName("ROLE_OWNER cannot access another company's branch (ownership pre-check)")
    void ownerCannotAccessAnotherCompanyBranch() {
        setupSecurityContextWithAuthorities("1", "ROLE_OWNER");
        RequestContext.setTenantId("1");
        RequestContext.setCompanyId("100");
        HttpServletRequest request = mock(HttpServletRequest.class);

        // Branch 5 belongs to company 200, not the active company 100.
        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 100L, 5L))
                .thenReturn(java.util.Optional.empty());

        assertThatThrownBy(() -> evaluator.verifyAccess(request, 5L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    @DisplayName("ROLE_OWNER cannot select an INACTIVE branch (rejected before all-access)")
    void ownerCannotSelectInactiveBranch() {
        setupSecurityContextWithAuthorities("1", "ROLE_OWNER");
        RequestContext.setTenantId("1");
        RequestContext.setCompanyId("100");
        HttpServletRequest request = mock(HttpServletRequest.class);

        Branch inactive = Branch.create(1L, 100L, "B5", "Branch 5");
        inactive.deactivate();
        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 100L, 5L))
                .thenReturn(java.util.Optional.of(inactive));

        assertThatThrownBy(() -> evaluator.verifyAccess(request, 5L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    @DisplayName("ROLE_TENANT_ADMIN can access any ACTIVE branch in the active company without assignment")
    void tenantAdminCanAccessActiveBranchInCompany() {
        setupSecurityContextWithAuthorities("1", "ROLE_TENANT_ADMIN");
        RequestContext.setTenantId("1");
        RequestContext.setCompanyId("100");
        HttpServletRequest request = mock(HttpServletRequest.class);

        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 100L, 5L))
                .thenReturn(java.util.Optional.of(Branch.create(1L, 100L, "B5", "Branch 5")));

        evaluator.verifyAccess(request, 5L);
    }

    @Test
    @DisplayName("ROLE_TENANT_ADMIN cannot access another company's branch (ownership pre-check)")
    void tenantAdminCannotAccessAnotherCompanyBranch() {
        setupSecurityContextWithAuthorities("1", "ROLE_TENANT_ADMIN");
        RequestContext.setTenantId("1");
        RequestContext.setCompanyId("100");
        HttpServletRequest request = mock(HttpServletRequest.class);

        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 100L, 5L))
                .thenReturn(java.util.Optional.empty());

        assertThatThrownBy(() -> evaluator.verifyAccess(request, 5L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    @DisplayName("ADMIN without assignment is rejected (no all-branch access)")
    void adminWithoutAssignmentRejected() {
        setupSecurityContextWithAuthorities("1", "ROLE_ADMIN");
        RequestContext.setTenantId("1");
        RequestContext.setCompanyId("100");
        HttpServletRequest request = mock(HttpServletRequest.class);

        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 100L, 5L))
                .thenReturn(java.util.Optional.of(Branch.create(1L, 100L, "B5", "Branch 5")));
        when(userBranchRepository.existsByTenantIdAndCompanyIdAndUserIdAndBranchId(1L, 100L, 1L, 5L))
                .thenReturn(false);

        assertThatThrownBy(() -> evaluator.verifyAccess(request, 5L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    @DisplayName("COMPANY_ADMIN and BRANCH_ALL_ACCESS authorities do not grant all-branch access")
    void deadAuthoritiesDoNotGrantAllAccess() {
        setupSecurityContextWithAuthorities("1", "COMPANY_ADMIN", "BRANCH_ALL_ACCESS");
        RequestContext.setTenantId("1");
        RequestContext.setCompanyId("100");
        HttpServletRequest request = mock(HttpServletRequest.class);

        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 100L, 5L))
                .thenReturn(java.util.Optional.of(Branch.create(1L, 100L, "B5", "Branch 5")));
        when(userBranchRepository.existsByTenantIdAndCompanyIdAndUserIdAndBranchId(1L, 100L, 1L, 5L))
                .thenReturn(false);

        assertThatThrownBy(() -> evaluator.verifyAccess(request, 5L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    @DisplayName("missing branch id is not interpreted as all-branch access")
    void missingBranchIdNotAllAccess() {
        setupSecurityContextWithAuthorities("1", "ROLE_OWNER");
        RequestContext.setTenantId("1");
        RequestContext.setCompanyId("100");
        HttpServletRequest request = mock(HttpServletRequest.class);

        assertThatThrownBy(() -> evaluator.verifyAccess(request, null))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    @DisplayName("required branch context on writes produces MISSING_BRANCH_CONTEXT")
    void requiredBranchContextThrowsMissing() {
        CurrentBranchProvider provider = new CurrentBranchProvider();
        // No BranchContext set for this thread.
        assertThatThrownBy(provider::getRequiredBranchId)
                .isInstanceOf(MissingBranchContextException.class);
    }
}
