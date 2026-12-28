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
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StockValuationAndLockServiceTest {

    @Test
    @DisplayName("applyLandedCostDelta updates StockBalance unitCost proportionally for stock still on hand")
    void applyLandedCostDeltaUpdatesUnitCostProportionally() {
        StockBalance balance = StockBalance.create(1L, 10L, 100L, 200L, 300L);
        ReflectionTestUtils.setField(balance, "onHandQty", new BigDecimal("6.000000"));
        ReflectionTestUtils.setField(balance, "unitCost", new BigDecimal("100.0000"));

        // Receipt originally had 10 units; 200 extra freight allocated (20/unit).
        // With 6 units still on hand, only 6 * 20 = 120 applies -> new unitCost = (600 + 120)/6 = 120.0000
        balance.applyLandedCostDelta(new BigDecimal("10.000000"), new BigDecimal("200.0000"));

        assertThat(balance.getUnitCost()).isEqualByComparingTo("120.0000");
    }

    @Test
    @DisplayName("allocateLandedCostToBalance updates persisted StockBalance unitCost")
    void allocateLandedCostToBalanceSavesUpdatedCost() {
        StockMovementRepository movementRepo = mock(StockMovementRepository.class);
        StockBalanceRepository balanceRepo = mock(StockBalanceRepository.class);
        WarehouseRepository warehouseRepo = mock(WarehouseRepository.class);
        ItemRepository itemRepo = mock(ItemRepository.class);
        UnitRepository unitRepo = mock(UnitRepository.class);

        StockMovementServiceImpl service = new StockMovementServiceImpl(
                movementRepo, balanceRepo, warehouseRepo, itemRepo, unitRepo);

        Unit unit = mock(Unit.class);
        when(unit.getId()).thenReturn(300L);
        when(unitRepo.findByTenantIdAndCompanyIdAndCode(1L, 10L, "PCS")).thenReturn(Optional.of(unit));

        StockBalance balance = StockBalance.create(1L, 10L, 100L, 200L, 300L);
        ReflectionTestUtils.setField(balance, "onHandQty", new BigDecimal("10.000000"));
        ReflectionTestUtils.setField(balance, "unitCost", new BigDecimal("100.0000"));
        when(balanceRepo.findForUpdate(1L, 10L, 100L, 200L, 300L)).thenReturn(Optional.of(balance));

        service.allocateLandedCostToBalance(
                1L, 10L, 100L, 200L, "PCS",
                new BigDecimal("10.000000"), new BigDecimal("250.0000"));

        assertThat(balance.getUnitCost()).isEqualByComparingTo("125.0000");
        verify(balanceRepo).save(balance);
    }

    @Test
    @DisplayName("First outbound stock issue locks company.stockValuationLockedFyId for the active fiscal year")
    void firstOutboundIssueLocksCompanyFiscalYear() {
        StockMovementRepository movementRepo = mock(StockMovementRepository.class);
        StockBalanceRepository balanceRepo = mock(StockBalanceRepository.class);
        WarehouseRepository warehouseRepo = mock(WarehouseRepository.class);
        ItemRepository itemRepo = mock(ItemRepository.class);
        UnitRepository unitRepo = mock(UnitRepository.class);
        CompanyRepository companyRepo = mock(CompanyRepository.class);
        CompanyFiscalYearRepository fyRepo = mock(CompanyFiscalYearRepository.class);

        StockMovementServiceImpl service = new StockMovementServiceImpl(
                movementRepo, balanceRepo, warehouseRepo, itemRepo, unitRepo);
        service.setCompanyRepository(companyRepo);
        service.setFiscalYearRepository(fyRepo);

        Warehouse wh = mock(Warehouse.class);
        when(wh.getBranchId()).thenReturn(1L);
        when(wh.getCode()).thenReturn("WH-1");
        when(wh.getAllowNegativeStock()).thenReturn(true);
        when(warehouseRepo.findByTenantIdAndCompanyIdAndId(1L, 10L, 100L)).thenReturn(Optional.of(wh));

        Item item = mock(Item.class);
        when(item.getSku()).thenReturn("SKU-1");
        when(item.getPurchasePrice()).thenReturn(new BigDecimal("100.00"));
        when(itemRepo.findByTenantIdAndCompanyIdAndId(1L, 10L, 200L)).thenReturn(Optional.of(item));

        Unit unit = mock(Unit.class);
        when(unit.getId()).thenReturn(300L);
        when(unitRepo.findByTenantIdAndCompanyIdAndId(1L, 10L, 300L)).thenReturn(Optional.of(unit));

        StockBalance balance = StockBalance.create(1L, 10L, 100L, 200L, 300L);
        ReflectionTestUtils.setField(balance, "onHandQty", new BigDecimal("10.000000"));
        ReflectionTestUtils.setField(balance, "unitCost", new BigDecimal("100.0000"));
        when(balanceRepo.findByTenantIdAndCompanyIdAndWarehouseIdAndItemIdAndUnitId(1L, 10L, 100L, 200L, 300L))
                .thenReturn(Optional.of(balance));
        when(balanceRepo.findForUpdate(1L, 10L, 100L, 200L, 300L)).thenReturn(Optional.of(balance));
        when(movementRepo.save(any(StockMovement.class))).thenAnswer(inv -> {
            StockMovement m = inv.getArgument(0);
            ReflectionTestUtils.setField(m, "id", 1L);
            return m;
        });

        Company company = Company.create(1L, "C1", "Test Co");
        ReflectionTestUtils.setField(company, "id", 10L);
        when(companyRepo.findById(10L)).thenReturn(Optional.of(company));
        when(fyRepo.findByTenantIdAndCompanyIdAndId(1L, 10L, 5L)).thenReturn(Optional.of(mock(com.erp.platform.identity.domain.CompanyFiscalYear.class)));

        com.erp.business.inventory.interfaces.stock.StockReceiptRequest req =
                new com.erp.business.inventory.interfaces.stock.StockReceiptRequest(
                        "SALES_INVOICE", 1L, "SL-001", Instant.now(), "admin", "Sale",
                        java.util.List.of(new com.erp.business.inventory.interfaces.stock.StockMovementLineRequest(
                                100L, 200L, "PCS", new BigDecimal("2"))),
                        1L, 5L);

        when(unitRepo.findByTenantIdAndCompanyIdAndCode(1L, 10L, "PCS")).thenReturn(Optional.of(unit));
        service.postIssueBatch(1L, 10L, req);

        assertThat(company.getStockValuationLockedFyId()).isEqualTo(5L);
        verify(companyRepo).save(company);
    }
}
