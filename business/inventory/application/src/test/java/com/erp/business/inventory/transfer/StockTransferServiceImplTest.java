package com.erp.business.inventory.transfer;

import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.domain.WarehouseType;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.StockTransferRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.stock.StockMovementService;
import com.erp.business.inventory.transfer.dto.CreateStockTransferRequest;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.shared.numbering.DocumentNumberService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StockTransferServiceImplTest {

    @Mock
    private StockTransferRepository transferRepository;
    @Mock
    private WarehouseRepository warehouseRepository;
    @Mock
    private ItemRepository itemRepository;
    @Mock
    private UnitRepository unitRepository;
    @Mock
    private StockMovementService stockMovementService;
    @Mock
    private DocumentNumberService documentNumberService;
    @Mock
    private BusinessContextAccessor context;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private BranchScopeGuard branchScopeGuard;

    @InjectMocks
    private StockTransferServiceImpl transferService;

    private Warehouse warehouse(Long id, Long branchId) {
        return Warehouse.builder()
                .code("W" + id)
                .name("Warehouse " + id)
                .type(WarehouseType.GENERAL)
                .branchId(branchId)
                .build();
    }

    @Test
    void createTransferAllowsCrossBranchDestinationOwnedBySameCompany() {
        transferService.setBranchScopeGuard(branchScopeGuard);
        when(warehouseRepository.findByTenantIdAndCompanyIdAndId(1L, 2L, 1L))
                .thenReturn(Optional.of(warehouse(1L, 5L)));
        when(warehouseRepository.findByTenantIdAndCompanyIdAndId(1L, 2L, 2L))
                .thenReturn(Optional.of(warehouse(2L, 6L)));
        when(context.findFiscalYearId()).thenReturn(null);
        when(documentNumberService.nextNumber(eq(1L), eq(2L), eq(5L), eq("STOCK_TRANSFER"), anyString(), anyString()))
                .thenReturn("TRF-1");
        when(transferRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        CreateStockTransferRequest request = new CreateStockTransferRequest(
                null, 1L, 2L, null, null, null, null, List.of());

        transferService.createTransfer(1L, 2L, request);

        verify(branchScopeGuard).assertEntityBranchAccess(5L);
        verify(branchScopeGuard).verifyBranchOwnership(1L, 2L, 6L);
    }

    @Test
    void createTransferRejectsUnauthorizedSourceBranch() {
        transferService.setBranchScopeGuard(branchScopeGuard);
        when(warehouseRepository.findByTenantIdAndCompanyIdAndId(1L, 2L, 1L))
                .thenReturn(Optional.of(warehouse(1L, 5L)));
        when(warehouseRepository.findByTenantIdAndCompanyIdAndId(1L, 2L, 2L))
                .thenReturn(Optional.of(warehouse(2L, 6L)));
        lenient().doThrow(new UnauthorizedBranchAccessException("denied"))
                .when(branchScopeGuard).assertEntityBranchAccess(5L);

        CreateStockTransferRequest request = new CreateStockTransferRequest(
                null, 1L, 2L, null, null, null, null, List.of());

        assertThatThrownBy(() -> transferService.createTransfer(1L, 2L, request))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }
}