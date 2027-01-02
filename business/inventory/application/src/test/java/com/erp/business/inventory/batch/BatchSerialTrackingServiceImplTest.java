package com.erp.business.inventory.batch;

import com.erp.business.inventory.batch.dto.ExpiryReportResponse;
import com.erp.business.inventory.batch.exception.BatchSerialConflictException;
import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.ItemBatch;
import com.erp.business.inventory.domain.ItemSerialNumber;
import com.erp.business.inventory.domain.ItemSerialStatus;
import com.erp.business.inventory.domain.ItemType;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.domain.UnitDimension;
import com.erp.business.inventory.infrastructure.persistence.ItemBatchRepository;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.ItemSerialNumberRepository;
import com.erp.business.inventory.interfaces.batch.InboundBatchSerialRequest;
import com.erp.business.inventory.interfaces.batch.OutboundLotAllocation;
import com.erp.business.inventory.interfaces.batch.OutboundLotRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BatchSerialTrackingServiceImplTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;
    private static final Long BRANCH_ID = 5L;
    private static final Unit UOM = Unit.create(TENANT_ID, COMPANY_ID, "Pieces", "PCS",
            UnitDimension.COUNT, "pcs", 0, null, null, null);

    @Mock
    private ItemRepository itemRepository;

    @Mock
    private ItemBatchRepository batchRepository;

    @Mock
    private ItemSerialNumberRepository serialRepository;

    @Mock
    private com.erp.business.inventory.infrastructure.persistence.WarehouseRepository warehouseRepository;

    @Mock
    private com.erp.platform.business.context.BusinessContextAccessor context;

    private BatchSerialTrackingServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new BatchSerialTrackingServiceImpl(itemRepository, batchRepository, serialRepository);
        service.setWarehouseRepository(warehouseRepository);
        service.setContext(context);
    }

    @Test
    void enforcesItemTypeTrackingGuards() {
        assertThatIllegalArgumentException().isThrownBy(() -> Item.create(
                TENANT_ID, COMPANY_ID, "SRV-1", "Consulting", UOM, BigDecimal.TEN,
                Item.ItemChanges.builder().itemType(ItemType.SERVICE).isBatchTracked(true).build()));

        assertThatIllegalArgumentException().isThrownBy(() -> Item.create(
                TENANT_ID, COMPANY_ID, "DISH-1", "Veg Momo", UOM, BigDecimal.TEN,
                Item.ItemChanges.builder().itemType(ItemType.FINISHED_GOODS).isSerialTracked(true).build()));

        assertThatIllegalArgumentException().isThrownBy(() -> Item.create(
                TENANT_ID, COMPANY_ID, "RAW-1", "Milk", UOM, BigDecimal.TEN,
                Item.ItemChanges.builder().itemType(ItemType.RAW_MATERIAL).isSerialTracked(true).build()));

        Item rawBatch = Item.create(
                TENANT_ID, COMPANY_ID, "RAW-2", "Cream", UOM, BigDecimal.TEN,
                Item.ItemChanges.builder().itemType(ItemType.RAW_MATERIAL).isBatchTracked(true).isExpiryTracked(true).build());
        assertThat(rawBatch.getIsBatchTracked()).isTrue();
        assertThat(rawBatch.getIsExpiryTracked()).isTrue();

        assertThatIllegalArgumentException().isThrownBy(() -> Item.create(
                TENANT_ID, COMPANY_ID, "GD-1", "Phone", UOM, BigDecimal.TEN,
                Item.ItemChanges.builder().itemType(ItemType.GOODS).isBatchTracked(true).isSerialTracked(true).build()));
    }

    @Test
    void bypassesTrackingForUntrackedAndFinishedGoodsItems() {
        Item plainGood = Item.create(TENANT_ID, COMPANY_ID, "SKU-PLAIN", "Notebook", UOM, BigDecimal.TEN, null);
        when(itemRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 100L))
                .thenReturn(Optional.of(plainGood));

        OutboundLotAllocation alloc = service.allocateOutbound(new OutboundLotRequest(
                TENANT_ID, COMPANY_ID, BRANCH_ID, 100L, BigDecimal.ONE, null, null,
                LocalDate.now(BatchSerialTrackingServiceImpl.NEPAL_ZONE), 99L));

        assertThat(alloc).isEqualTo(OutboundLotAllocation.empty());
        verify(batchRepository, never()).save(any());
        verify(serialRepository, never()).save(any());
    }

    @Test
    void fefoPicksEarliestUnexpiredBatchAndSkipsExpired() {
        LocalDate today = LocalDate.now(BatchSerialTrackingServiceImpl.NEPAL_ZONE);
        Item batchItem = Item.create(TENANT_ID, COMPANY_ID, "MED-1", "Paracetamol", UOM, BigDecimal.TEN,
                Item.ItemChanges.builder().isInventoryTracked(true).isBatchTracked(true).isExpiryTracked(true).build());
        ReflectionTestUtils.setField(batchItem, "id", 200L);

        ItemBatch expired = ItemBatch.create(TENANT_ID, COMPANY_ID, BRANCH_ID, 200L, "B-EXP",
                today.minusMonths(6), today.minusDays(1), new BigDecimal("50"), new BigDecimal("5"));
        ItemBatch soon = ItemBatch.create(TENANT_ID, COMPANY_ID, BRANCH_ID, 200L, "B-SOON",
                today.minusMonths(2), today.plusDays(15), new BigDecimal("5"), new BigDecimal("5"));
        ItemBatch later = ItemBatch.create(TENANT_ID, COMPANY_ID, BRANCH_ID, 200L, "B-LATER",
                today.minusDays(10), today.plusDays(90), new BigDecimal("10"), new BigDecimal("5"));

        when(itemRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 200L))
                .thenReturn(Optional.of(batchItem));
        when(batchRepository.findFefoForUpdateByBranch(TENANT_ID, COMPANY_ID, BRANCH_ID, 200L))
                .thenReturn(List.of(expired, soon, later));

        OutboundLotAllocation alloc = service.allocateOutbound(new OutboundLotRequest(
                TENANT_ID, COMPANY_ID, BRANCH_ID, 200L, new BigDecimal("7"), null, null, today, 501L));

        assertThat(alloc.batchNumber()).isEqualTo("B-SOON, B-LATER");
        assertThat(alloc.expiryDate()).isEqualTo(today.plusDays(15));
        assertThat(expired.getQuantityOnHand()).isEqualByComparingTo("50");
        assertThat(soon.getQuantityOnHand()).isEqualByComparingTo("0");
        assertThat(later.getQuantityOnHand()).isEqualByComparingTo("8");
    }

    @Test
    void fefoBlocksSellingWhenOnlyExpiredStockRemains() {
        LocalDate today = LocalDate.now(BatchSerialTrackingServiceImpl.NEPAL_ZONE);
        Item batchItem = Item.create(TENANT_ID, COMPANY_ID, "MED-2", "Antibiotic", UOM, BigDecimal.TEN,
                Item.ItemChanges.builder().isInventoryTracked(true).isBatchTracked(true).isExpiryTracked(true).build());
        ReflectionTestUtils.setField(batchItem, "id", 201L);

        ItemBatch expired = ItemBatch.create(TENANT_ID, COMPANY_ID, BRANCH_ID, 201L, "B-OLD",
                today.minusMonths(8), today.minusDays(3), new BigDecimal("10"), new BigDecimal("5"));

        when(itemRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 201L))
                .thenReturn(Optional.of(batchItem));
        when(batchRepository.findFefoForUpdateByBranch(TENANT_ID, COMPANY_ID, BRANCH_ID, 201L))
                .thenReturn(List.of(expired));

        assertThatThrownBy(() -> service.allocateOutbound(new OutboundLotRequest(
                TENANT_ID, COMPANY_ID, BRANCH_ID, 201L, BigDecimal.ONE, null, null, today, 502L)))
                .isInstanceOf(BatchSerialConflictException.class)
                .hasMessageContaining("expired");
    }

    @Test
    void serialSaleTransitionsStatusToSoldAndCalculatesWarranty() {
        Item serialItem = Item.create(TENANT_ID, COMPANY_ID, "LAP-1", "Laptop", UOM, new BigDecimal("50000"),
                Item.ItemChanges.builder().isInventoryTracked(true).isSerialTracked(true).warrantyMonths(24).build());
        ReflectionTestUtils.setField(serialItem, "id", 300L);

        ItemSerialNumber serial = ItemSerialNumber.receive(
                TENANT_ID, COMPANY_ID, BRANCH_ID, 300L, "SN-9001", new BigDecimal("40000"), null);

        LocalDate saleDate = LocalDate.of(2026, 12, 28);
        when(itemRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 300L))
                .thenReturn(Optional.of(serialItem));
        when(serialRepository.findBySerialForUpdate(TENANT_ID, COMPANY_ID, 300L, "SN-9001"))
                .thenReturn(Optional.of(serial));

        OutboundLotAllocation alloc = service.allocateOutbound(new OutboundLotRequest(
                TENANT_ID, COMPANY_ID, BRANCH_ID, 300L, BigDecimal.ONE, null, List.of("SN-9001"), saleDate, 777L));

        assertThat(alloc.serialNumber()).isEqualTo("SN-9001");
        assertThat(alloc.warrantyUntil()).isEqualTo(LocalDate.of(2028, 12, 28));
        assertThat(serial.getStatus()).isEqualTo(ItemSerialStatus.SOLD);
        assertThat(serial.getSalesInvoiceId()).isEqualTo(777L);
        assertThat(serial.getSoldAt()).isEqualTo(saleDate);
    }

    @Test
    void rejectsDuplicateSerialReceiptWithConflict() {
        Item serialItem = Item.create(TENANT_ID, COMPANY_ID, "LAP-2", "Router", UOM, new BigDecimal("5000"),
                Item.ItemChanges.builder().isInventoryTracked(true).isSerialTracked(true).warrantyMonths(12).build());
        ReflectionTestUtils.setField(serialItem, "id", 301L);

        ItemSerialNumber existing = ItemSerialNumber.receive(
                TENANT_ID, COMPANY_ID, BRANCH_ID, 301L, "SN-DUP", new BigDecimal("3000"), null);

        when(itemRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 301L))
                .thenReturn(Optional.of(serialItem));
        when(serialRepository.findBySerialForUpdate(TENANT_ID, COMPANY_ID, 301L, "SN-DUP"))
                .thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.recordInbound(new InboundBatchSerialRequest(
                TENANT_ID, COMPANY_ID, BRANCH_ID, 301L, BigDecimal.ONE, new BigDecimal("3000"),
                null, null, null, List.of("SN-DUP"), null)))
                .isInstanceOf(BatchSerialConflictException.class)
                .hasMessageContaining("Duplicate serial");
    }

    @Test
    void fefoAllocatesAcrossBranchesWhenBatchWasStoredUnderAnotherBranch() {
        LocalDate today = LocalDate.now(BatchSerialTrackingServiceImpl.NEPAL_ZONE);
        Item batchItem = Item.create(TENANT_ID, COMPANY_ID, "MED-3", "Antibiotic", UOM, BigDecimal.TEN,
                Item.ItemChanges.builder().isInventoryTracked(true).isBatchTracked(true).isExpiryTracked(true).build());
        ReflectionTestUtils.setField(batchItem, "id", 203L);

        // Batch row sits under a stale/other branch (e.g. legacy mismatch), while POS queries
        // the register's branch. The ledger is per-warehouse, so the sellable stock is valid.
        ItemBatch wrongBranch = ItemBatch.create(TENANT_ID, COMPANY_ID, BRANCH_ID + 1, 203L, "B-WRONG",
                today.minusMonths(1), today.plusDays(60), new BigDecimal("6"), new BigDecimal("5"));

        when(itemRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 203L))
                .thenReturn(Optional.of(batchItem));
        when(batchRepository.findFefoForUpdateByBranch(TENANT_ID, COMPANY_ID, BRANCH_ID, 203L))
                .thenReturn(List.of());
        when(batchRepository.findFefoForUpdateAnyBranch(TENANT_ID, COMPANY_ID, 203L))
                .thenReturn(List.of(wrongBranch));

        OutboundLotAllocation alloc = service.allocateOutbound(new OutboundLotRequest(
                TENANT_ID, COMPANY_ID, BRANCH_ID, 203L, new BigDecimal("2"), null, null, today, 501L));

        assertThat(alloc.batchNumber()).isEqualTo("B-WRONG");
        assertThat(wrongBranch.getQuantityOnHand()).isEqualByComparingTo("4");
    }

    @Test
    void grnWithNullBranchStoresBatchUnderWarehouseBranchAndPosCheckoutSucceeds() {
        LocalDate today = LocalDate.now(BatchSerialTrackingServiceImpl.NEPAL_ZONE);
        Item batchItem = Item.create(TENANT_ID, COMPANY_ID, "ITM-6286", "Sunflower Cooking Oil (1L)", UOM,
                new BigDecimal("500"), Item.ItemChanges.builder().isInventoryTracked(true)
                .isBatchTracked(true).isExpiryTracked(true).build());
        ReflectionTestUtils.setField(batchItem, "id", 6286L);

        com.erp.business.inventory.domain.Warehouse warehouse =
                org.mockito.Mockito.mock(com.erp.business.inventory.domain.Warehouse.class);
        when(warehouse.getBranchId()).thenReturn(BRANCH_ID);
        when(warehouseRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 99L))
                .thenReturn(Optional.of(warehouse));
        when(context.resolveWritableBranchId(COMPANY_ID, BRANCH_ID)).thenReturn(BRANCH_ID);
        when(itemRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 6286L))
                .thenReturn(Optional.of(batchItem));

        // The batch quantity is persisted in a tiny in-memory table so the full sequence runs.
        List<ItemBatch> rows = new java.util.ArrayList<>();
        lenient().when(batchRepository.findForUpdate(any(), any(), any(), any(), any())).thenAnswer(inv -> rows.stream()
                .filter(b -> b.getBranchId().equals(inv.getArgument(2))
                        && b.getBatchNumber().equals(inv.getArgument(4)))
                .findFirst());
        lenient().when(batchRepository.findFefoForUpdateByBranch(any(), any(), any(), any())).thenAnswer(inv -> rows.stream()
                .filter(b -> b.getBranchId().equals(inv.getArgument(2))
                        && b.getItemId().equals(inv.getArgument(3))
                        && b.getQuantityOnHand().signum() > 0)
                .toList());
        lenient().when(batchRepository.findFefoForUpdateAnyBranch(any(), any(), any())).thenAnswer(inv -> rows.stream()
                .filter(b -> b.getItemId().equals(inv.getArgument(2))
                        && b.getQuantityOnHand().signum() > 0)
                .toList());
        when(batchRepository.save(any(ItemBatch.class))).thenAnswer(inv -> {
            ItemBatch b = inv.getArgument(0);
            rows.removeIf(x -> x == b);
            rows.add(b);
            return b;
        });

        // 1. GRN 10 + 2 free = 12, with no document branch but a known warehouse.
        service.recordInbound(new InboundBatchSerialRequest(
                TENANT_ID, COMPANY_ID, null, 6286L, new BigDecimal("12"), new BigDecimal("500"),
                "B-001", null, LocalDate.of(2027, 12, 31), null, null, 99L));
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getBranchId()).isEqualTo(BRANCH_ID);
        assertThat(rows.get(0).getQuantityOnHand()).isEqualByComparingTo("12");

        // 2. Delivery OUT 5 + 1 free = 6 (SO reserve of 5 stays a balance reservation).
        OutboundLotAllocation delivery = service.allocateOutbound(new OutboundLotRequest(
                TENANT_ID, COMPANY_ID, null, 6286L, new BigDecimal("6"), null, null, today, 1L, 99L));
        assertThat(delivery.batchNumber()).isEqualTo("B-001");
        assertThat(rows.get(0).getQuantityOnHand()).isEqualByComparingTo("6");

        // 3. POS checkout for 2 on the register's branch must find the remaining 6.
        OutboundLotAllocation pos = service.allocateOutbound(new OutboundLotRequest(
                TENANT_ID, COMPANY_ID, BRANCH_ID, 6286L, new BigDecimal("2"), null, null, today, 2L, 99L));
        assertThat(pos.batchNumber()).isEqualTo("B-001");
        assertThat(rows.get(0).getQuantityOnHand()).isEqualByComparingTo("4");
    }

    @Test
    void generatesExpiryReportForExpiredAndExpiringBatches() {
        LocalDate today = LocalDate.now(BatchSerialTrackingServiceImpl.NEPAL_ZONE);
        ItemBatch expired = ItemBatch.create(TENANT_ID, COMPANY_ID, BRANCH_ID, 400L, "B-1",
                today.minusMonths(3), today.minusDays(2), new BigDecimal("4"), new BigDecimal("100"));
        ItemBatch soon = ItemBatch.create(TENANT_ID, COMPANY_ID, BRANCH_ID, 400L, "B-2",
                today.minusMonths(1), today.plusDays(30), new BigDecimal("6"), new BigDecimal("100"));
        ItemBatch safe = ItemBatch.create(TENANT_ID, COMPANY_ID, BRANCH_ID, 400L, "B-3",
                today.minusDays(5), today.plusDays(200), new BigDecimal("10"), new BigDecimal("100"));

        when(batchRepository.findBatches(TENANT_ID, COMPANY_ID, BRANCH_ID, null, false))
                .thenReturn(List.of(expired, soon, safe));
        when(itemRepository.findByTenantIdAndCompanyIdOrderBySkuAsc(TENANT_ID, COMPANY_ID))
                .thenReturn(List.of());

        ExpiryReportResponse report = service.getExpiryReport(TENANT_ID, COMPANY_ID, BRANCH_ID, 90);

        assertThat(report.expiredCount()).isEqualTo(1);
        assertThat(report.expiringSoonCount()).isEqualTo(1);
        assertThat(report.rows()).hasSize(2);
        assertThat(report.totalAtRiskValue()).isEqualByComparingTo("1000.00");
    }

    @Test
    void factoriesRejectMissingOrZeroBranchId() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                ItemBatch.create(TENANT_ID, COMPANY_ID, null, 200L, "B-NULL",
                        null, null, BigDecimal.ONE, BigDecimal.TEN));
        assertThatIllegalArgumentException().isThrownBy(() ->
                ItemBatch.create(TENANT_ID, COMPANY_ID, 0L, 200L, "B-ZERO",
                        null, null, BigDecimal.ONE, BigDecimal.TEN));
        assertThatIllegalArgumentException().isThrownBy(() ->
                ItemSerialNumber.receive(TENANT_ID, COMPANY_ID, null, 300L, "SN-NULL", BigDecimal.TEN, null));
        assertThatIllegalArgumentException().isThrownBy(() ->
                ItemSerialNumber.receive(TENANT_ID, COMPANY_ID, 0L, 300L, "SN-ZERO", BigDecimal.TEN, null));
    }

    @Test
    void recordInboundResolvesBranchViaBusinessContextAccessorAndNeverWritesZero() {
        Long resolvedBranchId = 42L;
        Item serialItem = Item.create(TENANT_ID, COMPANY_ID, "LAP-9", "Laptop Pro", UOM, new BigDecimal("50000"),
                Item.ItemChanges.builder().isInventoryTracked(true).isSerialTracked(true).warrantyMonths(12).build());
        ReflectionTestUtils.setField(serialItem, "id", 309L);

        when(itemRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 309L))
                .thenReturn(Optional.of(serialItem));
        when(serialRepository.findBySerialForUpdate(TENANT_ID, COMPANY_ID, 309L, "SN-42"))
                .thenReturn(Optional.empty());
        when(context.resolveWritableBranchId(COMPANY_ID, null)).thenReturn(resolvedBranchId);

        service.recordInbound(new InboundBatchSerialRequest(
                TENANT_ID, COMPANY_ID, null, 309L, BigDecimal.ONE, new BigDecimal("40000"),
                null, null, null, List.of("SN-42"), null));

        ArgumentCaptor<ItemSerialNumber> serialCaptor = ArgumentCaptor.forClass(ItemSerialNumber.class);
        verify(serialRepository).saveAndFlush(serialCaptor.capture());
        assertThat(serialCaptor.getValue().getBranchId()).isEqualTo(resolvedBranchId);
    }

    @Test
    void fefoIncludesZeroBranchOnlyWhenQueryingHeadOffice() {
        LocalDate today = LocalDate.now(BatchSerialTrackingServiceImpl.NEPAL_ZONE);
        Item batchItem = Item.create(TENANT_ID, COMPANY_ID, "MED-HO", "Syrup", UOM, BigDecimal.TEN,
                Item.ItemChanges.builder().isInventoryTracked(true).isBatchTracked(true).isExpiryTracked(true).build());
        ReflectionTestUtils.setField(batchItem, "id", 210L);

        ItemBatch legacyZeroBatch = ItemBatch.create(TENANT_ID, COMPANY_ID, 1L, 210L, "B-LEGACY-0",
                today.minusMonths(1), today.plusDays(45), new BigDecimal("5"), new BigDecimal("5"));
        ReflectionTestUtils.setField(legacyZeroBatch, "branchId", 0L);

        when(itemRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 210L))
                .thenReturn(Optional.of(batchItem));

        Long hoBranchId = 1L;
        Long nonHoBranchId = 2L;
        when(context.isHeadOfficeBranch(TENANT_ID, COMPANY_ID, hoBranchId)).thenReturn(true);
        when(context.isHeadOfficeBranch(TENANT_ID, COMPANY_ID, nonHoBranchId)).thenReturn(false);

        when(batchRepository.findFefoForUpdateByBranch(TENANT_ID, COMPANY_ID, hoBranchId, 210L, true))
                .thenReturn(List.of(legacyZeroBatch));
        OutboundLotAllocation hoAlloc = service.allocateOutbound(new OutboundLotRequest(
                TENANT_ID, COMPANY_ID, hoBranchId, 210L, new BigDecimal("2"), null, null, today, 801L));
        assertThat(hoAlloc.batchNumber()).isEqualTo("B-LEGACY-0");
        verify(batchRepository).findFefoForUpdateByBranch(TENANT_ID, COMPANY_ID, hoBranchId, 210L, true);

        ItemBatch nonHoBatch = ItemBatch.create(TENANT_ID, COMPANY_ID, nonHoBranchId, 210L, "B-NON-HO",
                today.minusMonths(1), today.plusDays(60), new BigDecimal("4"), new BigDecimal("5"));
        when(batchRepository.findFefoForUpdateByBranch(TENANT_ID, COMPANY_ID, nonHoBranchId, 210L))
                .thenReturn(List.of(nonHoBatch));
        OutboundLotAllocation nonHoAlloc = service.allocateOutbound(new OutboundLotRequest(
                TENANT_ID, COMPANY_ID, nonHoBranchId, 210L, new BigDecimal("2"), null, null, today, 802L));
        assertThat(nonHoAlloc.batchNumber()).isEqualTo("B-NON-HO");
        verify(batchRepository).findFefoForUpdateByBranch(TENANT_ID, COMPANY_ID, nonHoBranchId, 210L);
        verify(batchRepository, never()).findFefoForUpdateByBranch(TENANT_ID, COMPANY_ID, nonHoBranchId, 210L, true);
    }
}
