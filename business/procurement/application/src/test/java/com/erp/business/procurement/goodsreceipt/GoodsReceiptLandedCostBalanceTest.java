package com.erp.business.procurement.goodsreceipt;

import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.unit.UnitService;
import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.business.procurement.goodsreceipt.domain.GoodsReceipt;
import com.erp.business.procurement.goodsreceipt.domain.GoodsReceiptLine;
import com.erp.business.procurement.goodsreceipt.domain.GoodsReceiptStatus;
import com.erp.business.procurement.goodsreceipt.domain.LandedCostAllocationMethod;
import com.erp.business.procurement.goodsreceipt.dto.AllocateLandedCostRequest;
import com.erp.business.procurement.goodsreceipt.dto.LandedCostItemRequest;
import com.erp.business.procurement.goodsreceipt.dto.LandedCostResponse;
import com.erp.business.procurement.goodsreceipt.infrastructure.persistence.GoodsReceiptLandedCostRepository;
import com.erp.business.procurement.goodsreceipt.infrastructure.persistence.GoodsReceiptRepository;
import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceRepository;
import com.erp.business.procurement.purchaseorder.infrastructure.persistence.PurchaseOrderRepository;
import com.erp.business.procurement.shared.infrastructure.persistence.ProcurementDocumentSequenceRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GoodsReceiptLandedCostBalanceTest {

    @Test
    @DisplayName("allocateLandedCosts updates receipt line effectiveUnitCost and propagates extra cost to stock_balances")
    void allocateLandedCostsUpdatesStockBalanceUnitCost() {
        GoodsReceiptRepository receiptRepo = mock(GoodsReceiptRepository.class);
        PurchaseInvoiceRepository invoiceRepo = mock(PurchaseInvoiceRepository.class);
        PurchaseOrderRepository orderRepo = mock(PurchaseOrderRepository.class);
        ProcurementDocumentSequenceRepository seqRepo = mock(ProcurementDocumentSequenceRepository.class);
        UnitService unitService = mock(UnitService.class);
        WarehouseService warehouseService = mock(WarehouseService.class);
        StockMovementService stockMovementService = mock(StockMovementService.class);
        GoodsReceiptLandedCostRepository landedCostRepo = mock(GoodsReceiptLandedCostRepository.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

        GoodsReceiptServiceImpl service = new GoodsReceiptServiceImpl(
                receiptRepo, invoiceRepo, orderRepo, seqRepo,
                unitService, warehouseService, stockMovementService,
                landedCostRepo, events, null);

        GoodsReceipt receipt = GoodsReceipt.builder()
                .grnNumber("GRN-0001")
                .purchaseOrderId(10L)
                .poNumber("PO-0001")
                .receiptDate(LocalDate.now())
                .supplierId(20L)
                .supplierCode("SUP-1")
                .supplierName("Import Vendor")
                .warehouseId(100L)
                .status(GoodsReceiptStatus.POSTED)
                .lines(new ArrayList<>())
                .build();
        receipt.assignScope(1L, 10L);
        ReflectionTestUtils.setField(receipt, "id", 50L);

        GoodsReceiptLine line = GoodsReceiptLine.builder()
                .lineNumber(1)
                .purchaseOrderLineId(1L)
                .itemId(200L)
                .itemCode("ITM-200")
                .itemName("Imported Steel")
                .uomCode("KG")
                .receivedQuantity(new BigDecimal("10.000000"))
                .unitPrice(new BigDecimal("100.0000"))
                .lineAmount(new BigDecimal("1000.0000"))
                .warehouseId(100L)
                .landedCostAllocated(BigDecimal.ZERO)
                .effectiveUnitCost(new BigDecimal("100.0000"))
                .build();
        receipt.getLines().add(line);

        when(receiptRepo.findByTenantIdAndCompanyIdAndId(1L, 10L, 50L)).thenReturn(Optional.of(receipt));
        when(landedCostRepo.findByTenantIdAndCompanyIdAndGoodsReceiptId(1L, 10L, 50L)).thenReturn(List.of());
        when(landedCostRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(receiptRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AllocateLandedCostRequest req = new AllocateLandedCostRequest(
                LandedCostAllocationMethod.BY_AMOUNT,
                List.of(new LandedCostItemRequest(
                        "FREIGHT",
                        new BigDecimal("250.00"),
                        null, "Freight Carrier", "FR-01", "Road freight")));

        LandedCostResponse res = service.allocateLandedCosts(1L, 10L, 50L, req, "admin");

        assertThat(res.totalLandedCostAllocated()).isEqualByComparingTo("250.00");
        assertThat(line.getEffectiveUnitCost()).isEqualByComparingTo("125.0000");

        verify(stockMovementService).allocateLandedCostToBalance(
                eq(1L), eq(10L), eq(100L), eq(200L), eq("KG"),
                eq(new BigDecimal("10.000000")),
                eq(new BigDecimal("250.0000")));
    }
}
