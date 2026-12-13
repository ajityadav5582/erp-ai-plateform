package com.erp.business.inventory.warehouse.service;

import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.domain.WarehouseType;
import com.erp.business.inventory.domain.WarehouseType;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.warehouse.dto.CreateWarehouseRequest;
import com.erp.business.inventory.warehouse.exception.WarehouseOperationException;
import com.erp.business.inventory.warehouse.mapper.WarehouseMapper;
import com.erp.platform.business.inventory.WarehouseUsageChecker;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.Optional;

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

    @Test
    void createWarehouseValidatesAuthorizedBranch() {
        warehouseService.setBranchScopeGuard(branchScopeGuard);
        CreateWarehouseRequest request = new CreateWarehouseRequest("WH1", "Warehouse 1",
                WarehouseType.GENERAL, 5L, null, null, null);

        when(warehouseRepository.existsByTenantIdAndCompanyIdAndCode(1L, 2L, "WH1")).thenReturn(false);
        when(warehouseRepository.existsByTenantIdAndCompanyIdAndName(1L, 2L, "Warehouse 1")).thenReturn(false);
        when(warehouseRepository.save(any(Warehouse.class))).thenAnswer(invocation -> invocation.getArgument(0));

        warehouseService.createWarehouse(1L, 2L, request);

        verify(branchScopeGuard).assertBranchAccess(5L);
    }

    @Test
    void createWarehouseRejectsUnauthorizedBranch() {
        warehouseService.setBranchScopeGuard(branchScopeGuard);
        CreateWarehouseRequest request = new CreateWarehouseRequest("WH1", "Warehouse 1",
                WarehouseType.GENERAL, 5L, null, null, null);

        doThrow(new UnauthorizedBranchAccessException("denied"))
                .when(branchScopeGuard).assertBranchAccess(5L);

        assertThatThrownBy(() -> warehouseService.createWarehouse(1L, 2L, request))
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
        org.springframework.test.util.ReflectionTestUtils.setField(warehouse, "id", 42L);
        Branch branch = Branch.create(1L, 2L, "KTM", "Kathmandu");
        when(warehouseRepository.findByTenantIdAndCompanyIdAndId(1L, 2L, 42L)).thenReturn(Optional.of(warehouse));
        when(branchRepository.findByTenantIdAndCompanyIdAndId(1L, 2L, 5L)).thenReturn(Optional.of(branch));

        warehouseService.setBranchDefaultWarehouse(1L, 2L, 42L);

        assertThat(branch.getDefaultWarehouseId()).isEqualTo(42L);
        verify(branchRepository).save(branch);
    }
}
