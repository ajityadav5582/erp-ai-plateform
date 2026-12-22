package com.erp.business.inventory.adjustment;

import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.domain.WarehouseType;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.StockAdjustmentRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.stock.StockMovementService;
import com.erp.business.inventory.adjustment.dto.CreateStockAdjustmentRequest;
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

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StockAdjustmentServiceImplTest {

    @Mock
    private StockAdjustmentRepository adjustmentRepository;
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
    private StockAdjustmentServiceImpl adjustmentService;

    private Warehouse warehouse(Long id, Long branchId) {
        return Warehouse.builder()
                .code("W" + id)
                .name("Warehouse " + id)
                .type(WarehouseType.GENERAL)
                .branchId(branchId)
                .build();
    }

    @Test
    void createAdjustmentValidatesWarehouseBranch() {
        adjustmentService.setBranchScopeGuard(branchScopeGuard);
        when(warehouseRepository.findByTenantIdAndCompanyIdAndId(1L, 2L, 1L))
                .thenReturn(Optional.of(warehouse(1L, 5L)));
        when(context.findFiscalYearId()).thenReturn(null);
        when(documentNumberService.nextNumber(eq(1L), eq(2L), eq(5L), eq("STOCK_ADJUSTMENT"), anyString(), anyString()))
                .thenReturn("ADJ-1");
        when(adjustmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        CreateStockAdjustmentRequest request = new CreateStockAdjustmentRequest(
                1L, LocalDate.now(), null, null, List.of());

        adjustmentService.createAdjustment(1L, 2L, request);

        verify(branchScopeGuard).assertBranchAccess(5L);
    }

    @Test
    void createAdjustmentRejectsUnauthorizedBranch() {
        adjustmentService.setBranchScopeGuard(branchScopeGuard);
        when(warehouseRepository.findByTenantIdAndCompanyIdAndId(1L, 2L, 1L))
                .thenReturn(Optional.of(warehouse(1L, 5L)));
        doThrow(new UnauthorizedBranchAccessException("denied"))
                .when(branchScopeGuard).assertBranchAccess(5L);

        CreateStockAdjustmentRequest request = new CreateStockAdjustmentRequest(
                1L, LocalDate.now(), null, null, List.of());

        assertThatThrownBy(() -> adjustmentService.createAdjustment(1L, 2L, request))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }
}