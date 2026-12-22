package com.erp.platform.identity.application;

import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.platform.identity.application.dto.BranchListResponse;
import com.erp.platform.identity.application.dto.CreateBranchRequest;
import com.erp.platform.identity.application.mapper.BranchMapper;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.UserBranch;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.DepartmentRepository;
import com.erp.platform.identity.infrastructure.persistence.UserBranchRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BranchServiceImplTest {

    @Mock
    private BranchRepository branchRepository;

    @Mock
    private DepartmentRepository departmentRepository;

    @Mock
    private UserBranchRepository userBranchRepository;

    private final BranchMapper branchMapper = new BranchMapper();

    private BranchServiceImpl service() {
        return new BranchServiceImpl(branchRepository, departmentRepository, branchMapper, userBranchRepository);
    }

    private UserBranch assignment(Long userId, Long branchId, Long tenantId, Long companyId, boolean primary) {
        return UserBranch.assign(UUID.randomUUID(), userId, branchId, tenantId, companyId, "system", Instant.now(), primary);
    }

    @Test
    @DisplayName("listMyBranches flags the user's primary branch and not others")
    void listMyBranchesPopulatesIsPrimary() {
        Long tenantId = 1L;
        Long companyId = 100L;
        Long userId = 7L;

        Branch ho = Branch.create(tenantId, companyId, "HO", "Head Office");
        Branch br2 = Branch.create(tenantId, companyId, "BR2", "Branch 2");
        setField(ho, "id", 1L);
        setField(br2, "id", 2L);

        when(userBranchRepository.findByTenantIdAndUserId(tenantId, userId)).thenReturn(List.of(
                assignment(userId, 1L, tenantId, companyId, true),
                assignment(userId, 2L, tenantId, companyId, false)
        ));
        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 1L)).thenReturn(Optional.of(ho));
        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 2L)).thenReturn(Optional.of(br2));

        List<BranchListResponse> result = service().listMyBranches(tenantId, companyId, userId);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).isPrimary()).isTrue();
        assertThat(result.get(1).isPrimary()).isFalse();
    }

    @Test
    @DisplayName("listMyBranches excludes assignments from another company")
    void listMyBranchesFiltersByCompany() {
        Long tenantId = 1L;
        Long companyId = 100L;
        Long otherCompanyId = 200L;
        Long userId = 7L;

        Branch ho = Branch.create(tenantId, companyId, "HO", "Head Office");
        setField(ho, "id", 1L);

        when(userBranchRepository.findByTenantIdAndUserId(tenantId, userId)).thenReturn(List.of(
                assignment(userId, 1L, tenantId, companyId, true),
                assignment(userId, 9L, tenantId, otherCompanyId, true)
        ));
        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 1L)).thenReturn(Optional.of(ho));

        List<BranchListResponse> result = service().listMyBranches(tenantId, companyId, userId);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).id()).isEqualTo(1L);
        assertThat(result.get(0).isPrimary()).isTrue();
    }

    @Test
    @DisplayName("listMyBranches returns all active company branches for TENANT_ADMIN/OWNER even without explicit assignment")
    void listMyBranchesReturnsAllActiveBranchesForAllBranchRole() {
        Long tenantId = 1L;
        Long companyId = 100L;
        Long userId = 1L;

        Branch b5 = Branch.create(tenantId, companyId, "B5", "Branch 5");
        Branch b6 = Branch.create(tenantId, companyId, "B6", "Branch 6");
        setField(b5, "id", 5L);
        setField(b6, "id", 6L);

        BranchAccessEvaluator evaluator = org.mockito.Mockito.mock(BranchAccessEvaluator.class);
        when(evaluator.hasAllBranchAccess()).thenReturn(true);
        when(userBranchRepository.findByTenantIdAndUserId(tenantId, userId)).thenReturn(List.of(
                assignment(userId, 5L, tenantId, companyId, true)
        ));
        when(branchRepository.findByTenantIdAndCompanyId(tenantId, companyId)).thenReturn(List.of(b5, b6));

        BranchServiceImpl svc = service();
        svc.setBranchAccessEvaluator(evaluator);

        List<BranchListResponse> result = svc.listMyBranches(tenantId, companyId, userId);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).id()).isEqualTo(5L);
        assertThat(result.get(0).isPrimary()).isTrue();
        assertThat(result.get(1).id()).isEqualTo(6L);
        assertThat(result.get(1).isPrimary()).isFalse();
    }

    @Test
    @DisplayName("createBranch auto-provisions default branch warehouse and binds defaultWarehouseId")
    void createBranchAutoProvisionsDefaultWarehouse() {
        Long tenantId = 1L;
        Long companyId = 100L;
        WarehouseService warehouseService = org.mockito.Mockito.mock(WarehouseService.class);
        WarehouseService.WarehouseResponse whResp = org.mockito.Mockito.mock(WarehouseService.WarehouseResponse.class);
        when(whResp.getId()).thenReturn(77L);
        when(branchRepository.existsByTenantIdAndCompanyIdAndBranchCode(tenantId, companyId, "JNK")).thenReturn(false);
        when(branchRepository.existsByTenantIdAndCompanyIdAndBranchName(tenantId, companyId, "Janakpur Branch")).thenReturn(false);
        when(branchRepository.save(org.mockito.ArgumentMatchers.any(Branch.class))).thenAnswer(inv -> {
            Branch b = inv.getArgument(0);
            if (b.getId() == null) {
                setField(b, "id", 22L);
            }
            return b;
        });
        when(warehouseService.createWarehouse(org.mockito.ArgumentMatchers.eq(tenantId), org.mockito.ArgumentMatchers.eq(companyId), org.mockito.ArgumentMatchers.any()))
                .thenReturn(whResp);

        BranchServiceImpl svc = service();
        svc.setWarehouseService(warehouseService);

        var response = svc.createBranch(tenantId, companyId,
                new CreateBranchRequest("JNK", "Janakpur Branch", "Janakpur", "1", null, null, null));

        assertThat(response.defaultWarehouseId()).isEqualTo(77L);
        org.mockito.Mockito.verify(warehouseService).createWarehouse(
                org.mockito.ArgumentMatchers.eq(tenantId),
                org.mockito.ArgumentMatchers.eq(companyId),
                org.mockito.ArgumentMatchers.argThat(req ->
                        "WH-JNK".equals(req.getCode()) && Long.valueOf(22L).equals(req.getBranchId())));
    }

    private void setField(Object target, String name, Object value) {
        org.springframework.test.util.ReflectionTestUtils.setField(target, name, value);
    }
}