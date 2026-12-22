package com.erp.business.inventory.warehouse.service;

import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.domain.WarehouseType;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.warehouse.dto.CreateWarehouseRequest;
import com.erp.business.inventory.warehouse.dto.WarehouseResponse;
import com.erp.business.inventory.warehouse.exception.WarehouseOperationException;
import com.erp.business.inventory.warehouse.mapper.WarehouseMapper;
import com.erp.platform.business.inventory.WarehouseUsageChecker;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WarehouseServiceImplTest {

    @Mock
    private WarehouseRepository warehouseRepository;

    @Mock
    private WarehouseMapper warehouseMapper;

    @Mock
    private PlatformTransactionManager transactionManager;

    @Mock
    private BranchScopeGuard branchScopeGuard;

    @Mock
    private WarehouseUsageChecker warehouseUsageChecker;

    @Mock
    private BranchRepository branchRepository;

    @InjectMocks
    private WarehouseServiceImpl warehouseService;

    @AfterEach
    void clearContext() {
        BranchContext.clear();
    }

    @Test
    void createWarehouseValidatesAuthorizedBranch() {
        warehouseService.setBranchScopeGuard(branchScopeGuard);
        CreateWarehouseRequest request = new CreateWarehouseRequest("WH1", "Warehouse 1",
                WarehouseType.GENERAL, 5L, null, null, null);

        when(warehouseRepository.existsByTenantIdAndCompanyIdAndCode(1L, 2L, "WH1")).thenReturn(false);
        when(warehouseRepository.existsByTenantIdAndCompanyIdAndName(1L, 2L, "Warehouse 1")).thenReturn(false);
        when(warehouseRepository.save(any(Warehouse.class))).thenAnswer(invocation -> invocation.getArgument(0));

        warehouseService.createWarehouse(1L, 2L, request);

        verify(branchScopeGuard).verifyBranchOwnership(1L, 2L, 5L);
    }

    @Test
    void createWarehouseBindsActiveBranchContextWhenRequestBranchOmitted() {
        warehouseService.setBranchScopeGuard(branchScopeGuard);
        BranchContext.setScope(new BranchContext.BranchScope(20L, Set.of(20L), false));
        CreateWarehouseRequest request = new CreateWarehouseRequest("WH-JNK", "Janakpur Store",
                WarehouseType.GENERAL, null, null, null, null);

        when(branchScopeGuard.resolveWritableBranch(null)).thenReturn(20L);
        when(warehouseRepository.existsByTenantIdAndCompanyIdAndCode(1L, 2L, "WH-JNK")).thenReturn(false);
        when(warehouseRepository.existsByTenantIdAndCompanyIdAndName(1L, 2L, "Janakpur Store")).thenReturn(false);
        when(warehouseRepository.save(any(Warehouse.class))).thenAnswer(invocation -> invocation.getArgument(0));

        warehouseService.createWarehouse(1L, 2L, request);

        ArgumentCaptor<Warehouse> captor = ArgumentCaptor.forClass(Warehouse.class);
        verify(warehouseRepository).save(captor.capture());
        assertThat(captor.getValue().getBranchId()).isEqualTo(20L);
    }

    @Test
    void createWarehouseRejectsUnauthorizedBranch() {
        warehouseService.setBranchScopeGuard(branchScopeGuard);
        BranchContext.setScope(new BranchContext.BranchScope(20L, Set.of(20L), false));
        CreateWarehouseRequest request = new CreateWarehouseRequest("WH1", "Warehouse 1",
                WarehouseType.GENERAL, 5L, null, null, null);

        doThrow(new UnauthorizedBranchAccessException("denied"))
                .when(branchScopeGuard).resolveWritableBranch(5L);

        assertThatThrownBy(() -> warehouseService.createWarehouse(1L, 2L, request))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void listWarehousesStrictlyFiltersByActiveBranch() {
        warehouseService.setBranchScopeGuard(branchScopeGuard);
        BranchContext.setScope(new BranchContext.BranchScope(20L, Set.of(20L), false));
        Warehouse jnkStore = Warehouse.create(1L, 2L, "WH-JNK", "Janakpur Store",
                WarehouseType.GENERAL, 20L, null, null);
        when(warehouseRepository.findByTenantIdAndCompanyIdAndBranchId(1L, 2L, 20L, PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(jnkStore)));
        when(warehouseMapper.toResponse(jnkStore)).thenReturn(mock(WarehouseResponse.class));

        Page<WarehouseResponse> result = warehouseService.listWarehouses(1L, 2L, false, PageRequest.of(0, 10));

        assertThat(result.getContent()).hasSize(1);
        verify(warehouseRepository).findByTenantIdAndCompanyIdAndBranchId(1L, 2L, 20L, PageRequest.of(0, 10));
    }

    @Test
    void listWarehousesRejectsIncludeAllBranchesForBranchRestrictedUser() {
        warehouseService.setBranchScopeGuard(branchScopeGuard);
        BranchContext.setScope(new BranchContext.BranchScope(20L, Set.of(20L), false));

        assertThatThrownBy(() -> warehouseService.listWarehouses(1L, 2L, true, PageRequest.of(0, 10)))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void listWarehousesAllowsIncludeAllBranchesForCompanyWideAdmin() {
        warehouseService.setBranchScopeGuard(branchScopeGuard);
        BranchContext.setScope(new BranchContext.BranchScope(10L, Set.of(), true));
        when(warehouseRepository.findByTenantIdAndCompanyId(1L, 2L, PageRequest.of(0, 10)))
                .thenReturn(Page.empty());

        warehouseService.listWarehouses(1L, 2L, true, PageRequest.of(0, 10));

        verify(warehouseRepository).findByTenantIdAndCompanyId(1L, 2L, PageRequest.of(0, 10));
    }

    @Test
    void listActiveWarehousesStrictlyFiltersByActiveBranchAndRejectsAllBranchesForNonAdmin() {
        warehouseService.setBranchScopeGuard(branchScopeGuard);
        BranchContext.setScope(new BranchContext.BranchScope(20L, Set.of(20L), false));
        when(warehouseRepository.findByTenantIdAndCompanyIdAndBranchIdAndIsActiveTrueOrderByCodeAsc(1L, 2L, 20L))
                .thenReturn(List.of());

        warehouseService.listActiveWarehouses(1L, 2L, false);

        verify(warehouseRepository).findByTenantIdAndCompanyIdAndBranchIdAndIsActiveTrueOrderByCodeAsc(1L, 2L, 20L);
        assertThatThrownBy(() -> warehouseService.listActiveWarehouses(1L, 2L, true))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void getWarehouseByIdEnforcesEntityBranchAccess() {
        warehouseService.setBranchScopeGuard(branchScopeGuard);
        Warehouse warehouse = mock(Warehouse.class);
        when(warehouse.getBranchId()).thenReturn(9L);
        when(warehouseRepository.findByTenantIdAndCompanyIdAndId(1L, 2L, 42L))
                .thenReturn(Optional.of(warehouse));
        doThrow(new UnauthorizedBranchAccessException("denied"))
                .when(branchScopeGuard).assertEntityBranchAccess(9L);

        assertThatThrownBy(() -> warehouseService.getWarehouseById(1L, 2L, 42L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
        verify(branchScopeGuard).assertEntityBranchAccess(9L);
    }

    @Test
    void getWarehouseByIdRejectsUnassignedWarehouseWhenBranchSelected() {
        warehouseService.setBranchScopeGuard(branchScopeGuard);
        BranchContext.setScope(new BranchContext.BranchScope(20L, Set.of(20L), false));
        Warehouse unbranched = Warehouse.create(1L, 2L, "WH-NULL", "Legacy Store",
                WarehouseType.GENERAL, null, null, null);
        ReflectionTestUtils.setField(unbranched, "id", 42L);
        when(warehouseRepository.findByTenantIdAndCompanyIdAndId(1L, 2L, 42L))
                .thenReturn(Optional.of(unbranched));

        assertThatThrownBy(() -> warehouseService.getWarehouseById(1L, 2L, 42L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void listWarehousesByBranchUsesAuthorizedReadBranch() {
        warehouseService.setBranchScopeGuard(branchScopeGuard);
        when(branchScopeGuard.resolveAuthorizedReadBranch(9L, true)).thenReturn(9L);
        when(warehouseRepository.findByTenantIdAndCompanyIdAndBranchIdOrderByCodeAsc(1L, 2L, 9L))
                .thenReturn(List.of());

        warehouseService.listWarehousesByBranch(1L, 2L, 9L);

        verify(branchScopeGuard).resolveAuthorizedReadBranch(9L, true);
        verify(warehouseRepository).findByTenantIdAndCompanyIdAndBranchIdOrderByCodeAsc(1L, 2L, 9L);
    }

    @Test
    void deactivateWarehouseRejectsWhenPosUsageCheckerBlocks() {
        warehouseService.setBranchScopeGuard(branchScopeGuard);
        warehouseService.setWarehouseUsageChecker(warehouseUsageChecker);
        Warehouse warehouse = Warehouse.create(1L, 2L, "WH1", "Warehouse 1", WarehouseType.GENERAL, 5L, null, null, null);
        when(warehouseRepository.findByTenantIdAndCompanyIdAndId(1L, 2L, 42L)).thenReturn(Optional.of(warehouse));
        when(warehouseUsageChecker.findDeactivationBlockReason(1L, 2L, 42L))
                .thenReturn(Optional.of("Active POS register uses WH1"));

        assertThatThrownBy(() -> warehouseService.deactivateWarehouse(1L, 2L, 42L))
                .isInstanceOf(WarehouseOperationException.class)
                .hasMessageContaining("Active POS register");
    }

    @Test
    void deactivateWarehouseRejectsWhenAssignedAsBranchDefault() {
        warehouseService.setBranchScopeGuard(branchScopeGuard);
        warehouseService.setBranchRepository(branchRepository);
        Warehouse warehouse = Warehouse.create(1L, 2L, "WH1", "Warehouse 1", WarehouseType.GENERAL, 5L, null, null, null);
        Branch branch = Branch.create(1L, 2L, "KTM", "Kathmandu");
        branch.assignDefaultWarehouse(42L);
        when(warehouseRepository.findByTenantIdAndCompanyIdAndId(1L, 2L, 42L)).thenReturn(Optional.of(warehouse));
        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 2L, 5L)).thenReturn(Optional.of(branch));

        assertThatThrownBy(() -> warehouseService.deactivateWarehouse(1L, 2L, 42L))
                .isInstanceOf(WarehouseOperationException.class)
                .hasMessageContaining("default warehouse for its branch");
    }

    @Test
    void setBranchDefaultWarehouseUpdatesOwningBranch() {
        warehouseService.setBranchScopeGuard(branchScopeGuard);
        warehouseService.setBranchRepository(branchRepository);
        Warehouse warehouse = Warehouse.create(1L, 2L, "WH1", "Warehouse 1", WarehouseType.GENERAL, 5L, null, null, null);
        ReflectionTestUtils.setField(warehouse, "id", 42L);
        Branch branch = Branch.create(1L, 2L, "KTM", "Kathmandu");
        when(warehouseRepository.findByTenantIdAndCompanyIdAndId(1L, 2L, 42L)).thenReturn(Optional.of(warehouse));
        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 2L, 5L)).thenReturn(Optional.of(branch));

        warehouseService.setBranchDefaultWarehouse(1L, 2L, 42L);

        assertThat(branch.getDefaultWarehouseId()).isEqualTo(42L);
        verify(branchRepository).save(branch);
    }
}
