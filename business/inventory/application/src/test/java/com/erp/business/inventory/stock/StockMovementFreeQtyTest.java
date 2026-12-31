package com.erp.business.inventory.stock;

import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.StockBalance;
import com.erp.business.inventory.domain.StockMovement;
import com.erp.business.inventory.domain.StockMovementType;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.StockBalanceRepository;
import com.erp.business.inventory.infrastructure.persistence.StockMovementRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StockMovementFreeQtyTest {

    @Test
    @DisplayName("Inbound receipt of 10 billed + 2 free dilutes WAC to ~83.3333 and keeps total valuation ~1000")
    void inboundFreeQtyDilutesWeightedAverageCost() {
        StockMovementRepository movementRepo = mock(StockMovementRepository.class);
        StockBalanceRepository balanceRepo = mock(StockBalanceRepository.class);
        WarehouseRepository warehouseRepo = mock(WarehouseRepository.class);
        ItemRepository itemRepo = mock(ItemRepository.class);
        UnitRepository unitRepo = mock(UnitRepository.class);

        StockMovementServiceImpl service = new StockMovementServiceImpl(
                movementRepo, balanceRepo, warehouseRepo, itemRepo, unitRepo);

        Warehouse wh = mock(Warehouse.class);
        when(wh.getBranchId()).thenReturn(1L);
        when(wh.getCode()).thenReturn("WH-1");
        when(wh.getAllowNegativeStock()).thenReturn(false);
        when(warehouseRepo.findByTenantIdAndCompanyIdAndId(1L, 10L, 100L)).thenReturn(Optional.of(wh));

        Item item = mock(Item.class);
        when(item.getSku()).thenReturn("SKU-1");
        when(itemRepo.findByTenantIdAndCompanyIdAndId(1L, 10L, 200L)).thenReturn(Optional.of(item));

        Unit unit = mock(Unit.class);
        when(unit.getId()).thenReturn(300L);
        when(unitRepo.findByTenantIdAndCompanyIdAndCode(1L, 10L, "PCS")).thenReturn(Optional.of(unit));
        when(unitRepo.findByTenantIdAndCompanyIdAndId(1L, 10L, 300L)).thenReturn(Optional.of(unit));

        StockBalance balance = StockBalance.create(1L, 10L, 100L, 200L, 300L);
        when(balanceRepo.findForUpdate(1L, 10L, 100L, 200L, 300L)).thenReturn(Optional.of(balance));
        when(movementRepo.findByTenantIdAndCompanyIdAndReferenceTypeAndReferenceIdAndMovementType(
                1L, 10L, "GOODS_RECEIPT", 55L, StockMovementType.IN)).thenReturn(List.of());
        when(movementRepo.save(any(StockMovement.class))).thenAnswer(inv -> {
            StockMovement m = inv.getArgument(0);
            ReflectionTestUtils.setField(m, "id", 1L);
            return m;
        });

        BigDecimal dilutedUnitCost = new BigDecimal("1000.0000")
                .divide(new BigDecimal("12"), 4, RoundingMode.HALF_UP); // 83.3333

        StockReceiptRequest req = new StockReceiptRequest(
                "GOODS_RECEIPT", 55L, "GRN-000055", Instant.now(), "buyer", "Buy 10 get 2 free",
                List.of(new StockMovementLineRequest(
                        100L, 200L, "PCS",
                        new BigDecimal("12"),
                        dilutedUnitCost,
                        "BATCH-F1",
                        LocalDate.of(2028, 12, 31),
                        new BigDecimal("2"),
                        LocalDate.of(2026, 1, 15))),
                1L, 5L);

        StockMovementBatchResult result = service.postReceiptBatch(1L, 10L, req);

        assertThat(result.movements()).hasSize(1);
        StockMovement movement = result.movements().get(0);
        assertThat(movement.getQuantity()).isEqualByComparingTo("12.000000");
        assertThat(movement.getFreeQty()).isEqualByComparingTo("2.000000");
        assertThat(movement.getUnitCost()).isEqualByComparingTo("83.3333");
        assertThat(balance.getOnHandQty()).isEqualByComparingTo("12.000000");
        assertThat(balance.getUnitCost()).isEqualByComparingTo("83.3333");

        BigDecimal totalValuation = balance.getOnHandQty().multiply(balance.getUnitCost());
        assertThat(totalValuation).isBetween(new BigDecimal("999.99"), new BigDecimal("1000.01"));
        verify(balanceRepo).save(balance);
    }
}
