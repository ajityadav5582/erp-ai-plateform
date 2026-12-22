package com.erp.platform.identity.application;

import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.dto.CreateDepartmentRequest;
import com.erp.platform.identity.application.dto.DepartmentListResponse;
import com.erp.platform.identity.application.dto.DepartmentResponse;
import com.erp.platform.identity.application.mapper.DepartmentMapper;
import com.erp.platform.identity.domain.Department;
import com.erp.platform.identity.domain.DepartmentStatus;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.infrastructure.persistence.DepartmentRepository;
import com.erp.platform.identity.interfaces.rest.filter.BranchFilter;
import com.erp.platform.security.authentication.AuthenticatedUser;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BranchIsolationHardeningTest {

    @Mock
    private CurrentBranchProvider branchProvider;

    @Mock
    private BranchAccessEvaluator branchAccessEvaluator;

    @Mock
    private DepartmentRepository departmentRepository;

    @Mock
    private DepartmentMapper departmentMapper;

    private BranchScopeGuard guard;
    private DepartmentServiceImpl departmentService;

    @BeforeEach
    void setUp() {
        BranchContext.clear();
        RequestContext.clear();
        SecurityContextHolder.clearContext();
        guard = new BranchScopeGuard(branchProvider, branchAccessEvaluator);
        departmentService = new DepartmentServiceImpl(departmentRepository, departmentMapper);
        departmentService.setBranchScopeGuard(guard);
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
        RequestContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void resolveWritableBranchDefaultsNullBodyToSelectedHeaderBranch() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));
        when(branchProvider.getRequiredBranchId()).thenReturn(5L);

        assertThat(guard.resolveWritableBranch(null)).isEqualTo(5L);
        assertThat(guard.resolveWritableBranch(5L)).isEqualTo(5L);
    }

    @Test
    void resolveWritableBranchRejectsBodyMismatchWithSelectedHeaderBranch() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));
        when(branchProvider.getRequiredBranchId()).thenReturn(5L);

        assertThatThrownBy(() -> guard.resolveWritableBranch(9L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void resolveAuthorizedReadBranchFailsClosedForStandardUserWithoutBranch() {
        BranchContext.setScope(new BranchContext.BranchScope(null, Set.of(5L), false));

        assertThatThrownBy(() -> guard.resolveAuthorizedReadBranch(null, true))
                .isInstanceOf(MissingBranchContextException.class);
    }

    @Test
    void resolveAuthorizedReadBranchAllowsCompanyWideForOwnerWithoutBranch() {
        BranchContext.setScope(new BranchContext.BranchScope(null, Set.of(), true));

        assertThat(guard.resolveAuthorizedReadBranch(null, true)).isNull();
    }

    @Test
    void resolveAuthorizedReadBranchRejectsMismatchedQueryParam() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));

        assertThatThrownBy(() -> guard.resolveAuthorizedReadBranch(8L, true))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void branchFilterReturnsStructured400AndClearsContextOnInvalidHeader() throws Exception {
        BranchFilter filter = new BranchFilter(branchAccessEvaluator);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/sales/invoices");
        request.addHeader("X-Branch-Id", "not-a-number");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentAsString()).contains("BRANCH_ID_INVALID");
        assertThat(BranchContext.getBranchId()).isNull();
        assertThat(BranchContext.getScope()).isNull();
    }

    @Test
    void branchFilterReturnsStructured403OnUnauthorizedBranchHeader() throws Exception {
        BranchFilter filter = new BranchFilter(branchAccessEvaluator);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/sales/invoices");
        request.addHeader("X-Branch-Id", "99");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        doThrow(new UnauthorizedBranchAccessException("Forbidden"))
                .when(branchAccessEvaluator).verifyAccess(request, 99L);

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("BRANCH_ACCESS_DENIED");
        assertThat(BranchContext.getBranchId()).isNull();
    }

    @Test
    void branchFilterIgnoresStaleUnauthorizedBranchHeaderOnCompaniesBootstrapGet() throws Exception {
        BranchFilter filter = new BranchFilter(branchAccessEvaluator);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/identity/companies");
        request.addHeader("X-Branch-Id", "99");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        doThrow(new UnauthorizedBranchAccessException("Branch 99 does not belong to company"))
                .when(branchAccessEvaluator).verifyAccess(request, 99L);

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        org.mockito.Mockito.verify(chain).doFilter(request, response);
        assertThat(BranchContext.getBranchId()).isNull();
    }

    @Test
    void branchFilterPopulatesScopeAndClearsAfterRequest() throws Exception {
        BranchFilter filter = new BranchFilter(branchAccessEvaluator);
        AuthenticatedUser principal = mock(AuthenticatedUser.class);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/sales/invoices");
        request.addHeader("X-Branch-Id", "7");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(branchAccessEvaluator.hasAllBranchAccess()).thenReturn(false);

        FilterChain chain = (req, res) -> {
            assertThat(BranchContext.getBranchId()).isEqualTo(7L);
            assertThat(BranchContext.getScope()).isNotNull();
            assertThat(BranchContext.getScope().isAuthorizedFor(7L)).isTrue();
            assertThat(BranchContext.getScope().isAuthorizedFor(8L)).isFalse();
        };

        filter.doFilter(request, response, chain);

        assertThat(BranchContext.getBranchId()).isNull();
        assertThat(BranchContext.getScope()).isNull();
    }

    @Test
    void departmentServiceEnforcesBranchIsolationOnListAndRead() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));
        PageRequest pageable = PageRequest.of(0, 10);
        Department dept5 = Department.builder()
                .departmentId(UUID.randomUUID())
                .tenantId(1L)
                .branchId(5L)
                .departmentCode("OPS")
                .departmentName("Operations")
                .status(DepartmentStatus.ACTIVE)
                .build();
        when(departmentRepository.findByTenantIdAndBranchId(1L, 5L, pageable))
                .thenReturn(new PageImpl<>(List.of(dept5)));
        when(departmentMapper.toListResponse(dept5)).thenReturn(mock(DepartmentListResponse.class));

        Page<DepartmentListResponse> result = departmentService.listDepartments(1L, pageable);
        assertThat(result.getContent()).hasSize(1);
        verify(departmentRepository).findByTenantIdAndBranchId(1L, 5L, pageable);

        UUID otherId = UUID.randomUUID();
        Department dept9 = Department.builder()
                .departmentId(otherId)
                .tenantId(1L)
                .branchId(9L)
                .departmentCode("FIN")
                .departmentName("Finance")
                .status(DepartmentStatus.ACTIVE)
                .build();
        when(departmentRepository.findByTenantIdAndDepartmentId(1L, otherId)).thenReturn(Optional.of(dept9));

        assertThatThrownBy(() -> departmentService.getDepartmentById(1L, otherId))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void departmentServiceCreateStampsActiveBranchWhenBodyOmitsBranch() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));
        when(branchProvider.getRequiredBranchId()).thenReturn(5L);
        CreateDepartmentRequest request = new CreateDepartmentRequest("OPS", "Operations", null, null, null, null);
        Department entity = Department.builder()
                .departmentId(UUID.randomUUID())
                .tenantId(1L)
                .branchId(5L)
                .departmentCode("OPS")
                .departmentName("Operations")
                .status(DepartmentStatus.ACTIVE)
                .build();
        when(departmentMapper.toEntity(any(), eq(1L))).thenReturn(entity);
        when(departmentRepository.save(entity)).thenReturn(entity);
        when(departmentMapper.toResponse(entity)).thenReturn(mock(DepartmentResponse.class));

        departmentService.createDepartment(1L, request);

        verify(departmentRepository).existsByTenantIdAndBranchIdAndDepartmentCode(1L, 5L, "OPS");
        verify(departmentRepository).save(entity);
    }
}
