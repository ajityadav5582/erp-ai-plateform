package com.erp.platform.identity.application;

import com.erp.platform.business.context.BranchReadFilter;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.UserBranch;
import com.erp.platform.identity.domain.exception.BranchOperationException;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserBranchRepository;
import com.erp.platform.identity.interfaces.rest.filter.BranchFilter;
import com.erp.platform.security.authentication.AuthenticatedUser;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdentityBranchContextResolverAndFilterTest {

    private static final Long TENANT_ID = 10L;
    private static final Long COMPANY_A_ID = 100L;
    private static final Long COMPANY_B_ID = 200L;
    private static final Long USER_ID = 50L;

    @Mock
    private BranchRepository branchRepository;

    @Mock
    private UserBranchRepository userBranchRepository;

    @AfterEach
    void tearDown() {
        BranchContext.clear();
        RequestContext.clear();
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Onboarding Tenant Owner (no companyId yet) gets empty BranchSnapshot with no error and zero DB loads")
    void onboardingTenantOwnerWithoutCompanyIdGetsEmptySnapshot() throws Exception {
        IdentityBranchContextResolver resolver = new IdentityBranchContextResolver(branchRepository, userBranchRepository);
        BranchAccessEvaluator evaluator = new BranchAccessEvaluator(userBranchRepository, branchRepository);
        BranchFilter filter = new BranchFilter(evaluator, resolver);

        authenticate(USER_ID, "ROLE_OWNER");
        TenantContext.setTenantId(TENANT_ID.toString());
        RequestContext.setTenantId(TENANT_ID.toString());
        // Intentionally leave RequestContext companyId unset (onboarding before company creation)

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/identity/companies");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<BranchContext.BranchSnapshot> captured = new AtomicReference<>();

        filter.doFilter(request, response, (req, res) -> captured.set(BranchContext.getSnapshot()));

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(captured.get()).isNotNull();
        assertThat(captured.get().isEmpty()).isTrue();
        assertThat(captured.get().tenantId()).isEqualTo(TENANT_ID);
        assertThat(captured.get().companyId()).isNull();
        assertThat(captured.get().selectedBranchId()).isNull();
        assertThat(BranchContext.getSnapshot()).isNull();
        verifyNoInteractions(branchRepository, userBranchRepository);
    }

    @Test
    @DisplayName("Second Tenant Admin (no isPrimary row) switching from Company A (stale X-Branch-Id) to multi-branch Company B auto-resolves to Company B HO without 403")
    void secondTenantAdminSwitchingWithStaleHeaderResolvesToCompanyBHeadOffice() throws Exception {
        Branch companyBHo = branch(201L, COMPANY_B_ID, "HO", "Head Office", true);
        Branch companyBBranch2 = branch(202L, COMPANY_B_ID, "POK", "Pokhara Branch", false);
        when(branchRepository.findByTenantIdAndCompanyId(TENANT_ID, COMPANY_B_ID))
                .thenReturn(List.of(companyBHo, companyBBranch2));

        IdentityBranchContextResolver resolver = new IdentityBranchContextResolver(branchRepository, userBranchRepository);
        BranchAccessEvaluator evaluator = new BranchAccessEvaluator(userBranchRepository, branchRepository);
        BranchFilter filter = new BranchFilter(evaluator, resolver);

        authenticate(USER_ID, "ROLE_TENANT_ADMIN");
        bindScope(COMPANY_B_ID);

        String staleCompanyABranchId = "101";
        List<String> bootstrapPaths = List.of(
                "/api/v1/identity/branches",
                "/api/v1/identity/branches/my",
                "/api/v1/identity/fiscal-years",
                "/api/v1/identity/companies"
        );

        for (String path : bootstrapPaths) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
            request.addHeader(BranchFilter.HEADER_BRANCH_ID, staleCompanyABranchId);
            MockHttpServletResponse response = new MockHttpServletResponse();
            AtomicReference<BranchContext.BranchSnapshot> captured = new AtomicReference<>();

            filter.doFilter(request, response, (req, res) -> captured.set(BranchContext.getSnapshot()));

            assertThat(response.getStatus()).as("Expected 200 on bootstrap path %s", path).isEqualTo(200);
            assertThat(captured.get()).isNotNull();
            assertThat(captured.get().matchesScope(TENANT_ID, COMPANY_B_ID)).isTrue();
            assertThat(captured.get().headOfficeBranchId()).isEqualTo(201L);
            assertThat(captured.get().selectedBranchId()).isEqualTo(201L);
            assertThat(captured.get().selectedHeadOffice()).isTrue();
            assertThat(captured.get().requestedOwned()).isFalse();
            assertThat(captured.get().allBranchesAllowed()).isTrue();
            assertThat(BranchContext.getSnapshot()).isNull();
        }

        // Omitting X-Branch-Id on a normal operational endpoint also resolves to Company B's HO
        MockHttpServletRequest normalGet = new MockHttpServletRequest("GET", "/api/v1/sales/invoices");
        MockHttpServletResponse normalRes = new MockHttpServletResponse();
        AtomicReference<Long> resolvedBranchInside = new AtomicReference<>();
        filter.doFilter(normalGet, normalRes, (req, res) -> resolvedBranchInside.set(BranchContext.getBranchId()));

        assertThat(normalRes.getStatus()).isEqualTo(200);
        assertThat(resolvedBranchInside.get()).isEqualTo(201L);

        // No user_branches queries needed for Tenant Admin
        verifyNoInteractions(userBranchRepository);
    }

    @Test
    @DisplayName("Non-admin user assigned only to Branch B cannot access Branch A via header or BusinessContextAccessor")
    void nonAdminAssignedToBranchBCannotAccessBranchA() throws Exception {
        Branch branchA = branch(101L, COMPANY_A_ID, "HO", "Head Office", true);
        Branch branchB = branch(102L, COMPANY_A_ID, "JNK", "Janakpur", false);
        when(branchRepository.findByTenantIdAndCompanyId(TENANT_ID, COMPANY_A_ID))
                .thenReturn(List.of(branchA, branchB));

        UserBranch assignmentB = UserBranch.assign(
                UUID.randomUUID(), USER_ID, 102L, TENANT_ID, COMPANY_A_ID, "system", Instant.now(), true);
        when(userBranchRepository.findByTenantIdAndUserId(TENANT_ID, USER_ID))
                .thenReturn(List.of(assignmentB));

        IdentityBranchContextResolver resolver = new IdentityBranchContextResolver(branchRepository, userBranchRepository);
        BranchAccessEvaluator evaluator = new BranchAccessEvaluator(userBranchRepository, branchRepository);
        BranchFilter filter = new BranchFilter(evaluator, resolver);
        BusinessContextAccessor accessor = wiredAccessor(resolver);

        authenticate(USER_ID, "ROLE_USER");
        bindScope(COMPANY_A_ID);

        // 1. Selecting Branch A in X-Branch-Id is rejected with 403 BRANCH_ACCESS_DENIED
        MockHttpServletRequest deniedReq = new MockHttpServletRequest("GET", "/api/v1/sales/invoices");
        deniedReq.addHeader(BranchFilter.HEADER_BRANCH_ID, "101");
        MockHttpServletResponse deniedRes = new MockHttpServletResponse();
        filter.doFilter(deniedReq, deniedRes, (req, res) -> {});

        assertThat(deniedRes.getStatus()).isEqualTo(403);
        assertThat(deniedRes.getContentAsString()).contains("BRANCH_ACCESS_DENIED");
        assertThat(BranchContext.getSnapshot()).isNull();

        // 2. Omitting X-Branch-Id defaults to primary assigned Branch B, and still blocks Branch A & consolidated reads
        MockHttpServletRequest okReq = new MockHttpServletRequest("POST", "/api/v1/sales/invoices");
        MockHttpServletResponse okRes = new MockHttpServletResponse();
        AtomicReference<BranchContext.BranchSnapshot> snapshotRef = new AtomicReference<>();
        AtomicReference<BranchReadFilter> readFilterRef = new AtomicReference<>();

        FilterChain chain = (req, res) -> {
            snapshotRef.set(BranchContext.getSnapshot());
            readFilterRef.set(accessor.resolveReadScope(null, false));

            assertThatThrownBy(() -> accessor.resolveWritableBranchId(COMPANY_A_ID, 101L))
                    .isInstanceOf(UnauthorizedBranchAccessException.class);
            assertThatThrownBy(() -> accessor.resolveReadScope(101L, false))
                    .isInstanceOf(UnauthorizedBranchAccessException.class);
            assertThatThrownBy(() -> accessor.resolveReadScope(null, true))
                    .isInstanceOf(UnauthorizedBranchAccessException.class);
        };

        filter.doFilter(okReq, okRes, chain);

        assertThat(okRes.getStatus()).isEqualTo(200);
        assertThat(snapshotRef.get().selectedBranchId()).isEqualTo(102L);
        assertThat(snapshotRef.get().selectedHeadOffice()).isFalse();
        assertThat(snapshotRef.get().allBranchesAllowed()).isFalse();
        assertThat(readFilterRef.get()).isEqualTo(new BranchReadFilter(102L, false, false));
    }

    @Test
    @DisplayName("BranchFilter loads snapshot once per HTTP request and BusinessContextAccessor serves all 5 port methods from cache")
    void singleDbLoadPerHttpRequestServesAllPortMethods() throws Exception {
        Branch hoBranch = branch(201L, COMPANY_B_ID, "HO", "Head Office", true);
        Branch pokBranch = branch(202L, COMPANY_B_ID, "POK", "Pokhara", false);
        when(branchRepository.findByTenantIdAndCompanyId(TENANT_ID, COMPANY_B_ID))
                .thenReturn(List.of(hoBranch, pokBranch));

        IdentityBranchContextResolver resolver = new IdentityBranchContextResolver(branchRepository, userBranchRepository);
        BranchAccessEvaluator evaluator = new BranchAccessEvaluator(userBranchRepository, branchRepository);
        BranchFilter filter = new BranchFilter(evaluator, resolver);
        BusinessContextAccessor accessor = wiredAccessor(resolver);

        authenticate(USER_ID, "ROLE_TENANT_ADMIN");
        bindScope(COMPANY_B_ID);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/sales/invoices");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
            assertThat(accessor.resolveHeadOfficeBranchId(TENANT_ID, COMPANY_B_ID)).isEqualTo(201L);
            assertThat(accessor.isHeadOfficeBranch(TENANT_ID, COMPANY_B_ID, 201L)).isTrue();
            assertThat(accessor.isHeadOfficeBranch(TENANT_ID, COMPANY_B_ID, 202L)).isFalse();
            assertThat(accessor.resolveWritableBranchId(COMPANY_B_ID, null)).isEqualTo(201L);
            assertThat(accessor.resolveWritableBranchId(COMPANY_B_ID, 202L)).isEqualTo(202L);
            assertThat(accessor.resolveSequenceBranchId(COMPANY_B_ID, null, false)).isEqualTo(201L);
            assertThat(accessor.resolveSequenceBranchId(COMPANY_B_ID, 0L, true)).isEqualTo(0L);
            assertThat(accessor.resolveReadScope(null, false)).isEqualTo(new BranchReadFilter(201L, false, true));
            assertThat(accessor.resolveReadScope(null, true)).isEqualTo(new BranchReadFilter(null, true, true));

            assertThatThrownBy(() -> accessor.resolveSequenceBranchId(COMPANY_B_ID, 0L, false))
                    .isInstanceOf(BranchOperationException.class);
            assertThatThrownBy(() -> accessor.resolveWritableBranchId(COMPANY_B_ID, 0L))
                    .isInstanceOf(BranchOperationException.class);
        });

        assertThat(response.getStatus()).isEqualTo(200);
        verify(branchRepository, times(1)).findByTenantIdAndCompanyId(TENANT_ID, COMPANY_B_ID);
        verifyNoMoreInteractions(branchRepository);
    }

    @Test
    @DisplayName("resolveSequenceBranchId never coerces branch-scoped sequences to 0L when no branch exists")
    void resolveSequenceBranchIdNeverCoercesBranchScopedToZero() {
        when(branchRepository.findByTenantIdAndCompanyId(TENANT_ID, COMPANY_B_ID))
                .thenReturn(List.of());

        IdentityBranchContextResolver resolver = new IdentityBranchContextResolver(branchRepository, userBranchRepository);
        BusinessContextAccessor accessor = wiredAccessor(resolver);

        authenticate(USER_ID, "ROLE_TENANT_ADMIN");
        bindScope(COMPANY_B_ID);

        assertThatThrownBy(() -> accessor.resolveSequenceBranchId(COMPANY_B_ID, null, false))
                .isInstanceOf(MissingBranchContextException.class);
        assertThat(accessor.resolveSequenceBranchId(COMPANY_B_ID, null, true)).isEqualTo(0L);
    }

    private BusinessContextAccessor wiredAccessor(IdentityBranchContextResolver resolver) {
        BusinessContextAccessor accessor = new BusinessContextAccessor();
        accessor.setBranchContextResolver(resolver);
        return accessor;
    }

    private void authenticate(Long userId, String... authorities) {
        AuthenticatedUser principal = mock(AuthenticatedUser.class);
        lenient().when(principal.getUserId()).thenReturn(userId.toString());
        List<SimpleGrantedAuthority> granted = java.util.Arrays.stream(authorities)
                .map(SimpleGrantedAuthority::new)
                .toList();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, "token", granted));
    }

    private void bindScope(Long companyId) {
        TenantContext.setTenantId(TENANT_ID.toString());
        RequestContext.setTenantId(TENANT_ID.toString());
        RequestContext.setCompanyId(companyId.toString());
        RequestContext.setUserId(USER_ID.toString());
    }

    private Branch branch(Long id, Long companyId, String code, String name, boolean headOffice) {
        Branch branch = Branch.create(TENANT_ID, companyId, code, name);
        if (headOffice) {
            branch.markAsHeadOffice();
        }
        ReflectionTestUtils.setField(branch, "id", id);
        return branch;
    }
}
