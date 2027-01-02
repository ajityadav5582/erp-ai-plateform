package com.erp.business.procurement.goodsreceipt;

import com.erp.business.inventory.interfaces.batch.BatchSerialTrackingService;
import com.erp.business.inventory.interfaces.batch.InboundBatchSerialRequest;
import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.supplier.SupplierService;
import com.erp.business.inventory.interfaces.tax.TaxRateService;
import com.erp.business.inventory.interfaces.unit.UnitService;
import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.business.procurement.goodsreceipt.domain.GoodsReceipt;
import com.erp.business.procurement.goodsreceipt.domain.GoodsReceiptLine;
import com.erp.business.procurement.goodsreceipt.domain.GoodsReceiptStatus;
import com.erp.business.procurement.goodsreceipt.dto.CreateGoodsReceiptRequest;
import com.erp.business.procurement.goodsreceipt.GoodsReceiptRecordedEvent;
import com.erp.business.procurement.goodsreceipt.dto.GoodsReceiptResponse;
import com.erp.business.procurement.goodsreceipt.infrastructure.persistence.GoodsReceiptLandedCostRepository;
import com.erp.business.procurement.goodsreceipt.infrastructure.persistence.GoodsReceiptRepository;
import com.erp.business.procurement.purchaseinvoice.PurchaseInvoiceServiceImpl;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoice;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseTaxCategory;
import com.erp.business.procurement.purchaseinvoice.dto.FastMatchPoRequest;
import com.erp.business.procurement.purchaseinvoice.dto.PurchaseInvoiceResponse;
import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceRepository;
import com.erp.business.procurement.purchaseorder.domain.PurchaseOrder;
import com.erp.business.procurement.purchaseorder.domain.PurchaseOrderLine;
import com.erp.business.procurement.purchaseorder.domain.PurchaseOrderLineStatus;
import com.erp.business.procurement.purchaseorder.infrastructure.persistence.PurchaseOrderRepository;
import com.erp.business.procurement.shared.infrastructure.persistence.ProcurementDocumentSequenceRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GoodsReceiptFreeQtyAndFastMatchTest {

    @Test
    void recordGrnWithFreeQtyDilutesCostAndPostsTotalPhysicalStock() {
        GoodsReceiptRepository receiptRepo = mock(GoodsReceiptRepository.class);
        PurchaseInvoiceRepository invoiceRepo = mock(PurchaseInvoiceRepository.class);
        PurchaseOrderRepository orderRepo = mock(PurchaseOrderRepository.class);
        ProcurementDocumentSequenceRepository seqRepo = mock(ProcurementDocumentSequenceRepository.class);
        UnitService unitService = mock(UnitService.class);
        WarehouseService warehouseService = mock(WarehouseService.class);
        StockMovementService stockMovementService = mock(StockMovementService.class);
        GoodsReceiptLandedCostRepository landedCostRepo = mock(GoodsReceiptLandedCostRepository.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        BusinessContextAccessor context = mock(BusinessContextAccessor.class);
        BatchSerialTrackingService batchService = mock(BatchSerialTrackingService.class);

        GoodsReceiptServiceImpl service = new GoodsReceiptServiceImpl(
                receiptRepo, invoiceRepo, orderRepo, seqRepo, unitService, warehouseService,
                stockMovementService, landedCostRepo, events, context);
        service.setBatchSerialTrackingService(batchService);

        when(context.findFiscalYearId()).thenReturn(3L);
        when(context.resolveSequenceBranchId(10L, 5L, false)).thenReturn(5L);
        com.erp.business.procurement.shared.domain.DocumentSequence seq =
                com.erp.business.procurement.shared.domain.DocumentSequence.startAt(1L, 10L, 5L, "GOODS_RECEIPT", "2083/84", 0L);
        when(seqRepo.findForUpdate(eq(1L), eq(10L), eq(5L), eq("GOODS_RECEIPT"), any())).thenReturn(Optional.of(seq));

        WarehouseService.WarehouseResponse wh = mock(WarehouseService.WarehouseResponse.class);
        when(wh.getId()).thenReturn(10L);
        when(wh.getCode()).thenReturn("WH-1");
        when(wh.getName()).thenReturn("Main WH");
        when(wh.getBranchId()).thenReturn(5L);
        when(wh.getIsActive()).thenReturn(true);
        when(warehouseService.findById(10L)).thenReturn(Optional.of(wh));
        when(warehouseService.validateWarehouse(10L)).thenReturn(true);

        UnitService.UnitResponse pcs = mock(UnitService.UnitResponse.class);
        when(pcs.getIsActive()).thenReturn(true);
        when(unitService.findByCode("PCS")).thenReturn(Optional.of(pcs));

        PurchaseOrder order = mock(PurchaseOrder.class);
        when(order.getId()).thenReturn(100L);
        when(order.getPoNumber()).thenReturn("PO-100");
        when(order.getBranchId()).thenReturn(5L);
        when(order.getWarehouseId()).thenReturn(10L);
        when(order.getWarehouseCode()).thenReturn("WH-1");
        when(order.getWarehouseName()).thenReturn("Main WH");
        when(order.getSupplierId()).thenReturn(50L);
        when(order.getSupplierCode()).thenReturn("SUP-50");
        when(order.getSupplierName()).thenReturn("Demo Supplier");
        when(order.getCurrency()).thenReturn("NPR");
        when(order.outstandingLines()).thenReturn(List.of(mock(PurchaseOrderLine.class)));

        PurchaseOrderLine poLine = mock(PurchaseOrderLine.class);
        when(poLine.getId()).thenReturn(101L);
        when(poLine.getLineNumber()).thenReturn(1);
        when(poLine.getItemId()).thenReturn(200L);
        when(poLine.getItemCode()).thenReturn("ITEM-200");
        when(poLine.getItemName()).thenReturn("Painkiller");
        when(poLine.getUomCode()).thenReturn("PCS");
        when(poLine.getUnitId()).thenReturn(1L);
        when(poLine.getQuantity()).thenReturn(new BigDecimal("10.000000"));
        when(poLine.outstandingQuantity()).thenReturn(new BigDecimal("10.000000"));
        when(poLine.getUnitPrice()).thenReturn(new BigDecimal("100.0000"));
        when(poLine.netAmount()).thenReturn(new BigDecimal("1000.0000"));
        when(poLine.getTaxRate()).thenReturn(new BigDecimal("13.00"));
        when(poLine.getStatus()).thenReturn(PurchaseOrderLineStatus.OPEN);
        when(order.findLine(1)).thenReturn(poLine);

        when(orderRepo.findByIdForUpdate(1L, 10L, 100L)).thenReturn(Optional.of(order));
        when(receiptRepo.saveAndFlush(any(GoodsReceipt.class))).thenAnswer(inv -> {
            GoodsReceipt r = inv.getArgument(0);
            ReflectionTestUtils.setField(r, "id", 55L);
            return r;
        });

        CreateGoodsReceiptRequest req = new CreateGoodsReceiptRequest(
                100L, LocalDate.of(2026, 12, 10), 10L, "WH-1", "Main WH",
                List.of(new CreateGoodsReceiptRequest.LineRequest(
                        1, new BigDecimal("10"), null, "10+2 scheme",
                        "B-001", LocalDate.of(2026, 1, 1), LocalDate.of(2028, 1, 1),
                        null, null, null, null, null, new BigDecimal("2"))),
                null, "DC-1", "Bonus scheme");

        GoodsReceiptResponse resp = service.record(1L, 10L, req, "receiver");

        assertThat(resp.lines()).hasSize(1);
        GoodsReceiptResponse.Line respLine = resp.lines().get(0);
        assertThat(respLine.receivedQuantity()).isEqualByComparingTo("10.000000");
        assertThat(respLine.freeQty()).isEqualByComparingTo("2.000000");
        assertThat(respLine.effectiveUnitCost()).isEqualByComparingTo("83.3333");
        assertThat(respLine.batchNumber()).isEqualTo("B-001");

        verify(order).receiveAgainstLine(1, new BigDecimal("10.000000"));

        ArgumentCaptor<InboundBatchSerialRequest> batchCaptor = ArgumentCaptor.forClass(InboundBatchSerialRequest.class);
        verify(batchService).recordInbound(batchCaptor.capture());
        assertThat(batchCaptor.getValue().quantity()).isEqualByComparingTo("12.000000");
        // The GRN passes its warehouse so the batch row's branch resolves from the warehouse
        // when the receipt's own branch is absent.
        assertThat(batchCaptor.getValue().warehouseId()).isEqualTo(10L);
        assertThat(batchCaptor.getValue().unitCost()).isEqualByComparingTo("83.3333");
        assertThat(batchCaptor.getValue().batchNumber()).isEqualTo("B-001");

        ArgumentCaptor<GoodsReceiptRecordedEvent> eventCaptor = ArgumentCaptor.forClass(GoodsReceiptRecordedEvent.class);
        verify(events).publishEvent(eventCaptor.capture());
        StockMovementLineRequest stockLine = eventCaptor.getValue().batch().lines().get(0);
        assertThat(stockLine.quantity()).isEqualByComparingTo("12.000000");
        assertThat(stockLine.effectiveFreeQty()).isEqualByComparingTo("2.000000");
        assertThat(stockLine.unitCost()).isEqualByComparingTo("83.3333");
        assertThat(stockLine.batchNumber()).isEqualTo("B-001");
        assertThat(stockLine.expiryDate()).isEqualTo(LocalDate.of(2028, 1, 1));
    }

    @Test
    void fastMatchForwardsBatchExpiryAndFreeQtyWhileTaxingOnlyBilled() {
        PurchaseInvoiceRepository invoiceRepo = mock(PurchaseInvoiceRepository.class);
        GoodsReceiptRepository receiptRepo = mock(GoodsReceiptRepository.class);
        ItemService itemService = mock(ItemService.class);
        SupplierService supplierService = mock(SupplierService.class);
        TaxRateService taxRateService = mock(TaxRateService.class);
        GoodsReceiptService goodsReceiptService = mock(GoodsReceiptService.class);
        BusinessContextAccessor context = mock(BusinessContextAccessor.class);
        when(context.findFiscalYearId()).thenReturn(3L);
        when(context.resolveSequenceBranchId(10L, 5L, false)).thenReturn(5L);

        PurchaseInvoiceServiceImpl service = new PurchaseInvoiceServiceImpl(
                invoiceRepo, receiptRepo, itemService, supplierService, taxRateService, goodsReceiptService, context);

        GoodsReceiptResponse.Line grnLine = new GoodsReceiptResponse.Line(
                201L, 1, 101L, 1L, "ITEM-01", "Syrup", "BTL", 12L,
                new BigDecimal("10"), new BigDecimal("100"), new BigDecimal("1000"),
                5L, "Scheme", null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("83.3333"),
                new BigDecimal("2"), "FM-01", LocalDate.of(2026, 2, 1), LocalDate.of(2028, 2, 1));

        GoodsReceiptResponse grnResp = new GoodsReceiptResponse(
                200L, "GRN-000200", 1L, 10L, 1L, 3L,
                100L, "PO-000100", LocalDate.of(2026, 12, 10), 50L, "SUP-50", "Supplier 50",
                "NPR", GoodsReceiptStatus.POSTED, null, null, new BigDecimal("1000"),
                5L, "WH-1", "Main WH", "CH-1", "Fast match", null, "user1",
                null, null, null, List.of(grnLine));

        when(goodsReceiptService.record(eq(1L), eq(10L), any(), eq("user1"))).thenReturn(grnResp);

        GoodsReceipt receiptEntity = mock(GoodsReceipt.class);
        when(receiptEntity.getId()).thenReturn(200L);
        when(receiptEntity.getGrnNumber()).thenReturn("GRN-000200");
        when(receiptEntity.getStatus()).thenReturn(GoodsReceiptStatus.POSTED);
        when(receiptEntity.getSupplierId()).thenReturn(50L);
        when(receiptEntity.getSupplierCode()).thenReturn("SUP-50");
        when(receiptEntity.getSupplierName()).thenReturn("Supplier 50");
        when(receiptEntity.getCurrency()).thenReturn("NPR");
        when(receiptEntity.getPurchaseOrderId()).thenReturn(100L);
        when(receiptEntity.getPoNumber()).thenReturn("PO-000100");

        GoodsReceiptLine receiptLineEntity = mock(GoodsReceiptLine.class);
        when(receiptLineEntity.getId()).thenReturn(201L);
        when(receiptLineEntity.getItemId()).thenReturn(1L);
        when(receiptLineEntity.getItemCode()).thenReturn("ITEM-01");
        when(receiptLineEntity.getItemName()).thenReturn("Syrup");
        when(receiptLineEntity.getUomCode()).thenReturn("BTL");
        when(receiptLineEntity.getReceivedQuantity()).thenReturn(new BigDecimal("10"));
        when(receiptLineEntity.getUnitPrice()).thenReturn(new BigDecimal("100"));
        when(receiptLineEntity.getFreeQty()).thenReturn(new BigDecimal("2"));
        when(receiptLineEntity.getBatchNumber()).thenReturn("FM-01");
        when(receiptLineEntity.getManufacturedDate()).thenReturn(LocalDate.of(2026, 2, 1));
        when(receiptLineEntity.getExpiryDate()).thenReturn(LocalDate.of(2028, 2, 1));
        when(receiptLineEntity.getTaxCategory()).thenReturn(PurchaseTaxCategory.TAXABLE);
        when(receiptEntity.getLines()).thenReturn(List.of(receiptLineEntity));

        when(receiptRepo.findByIdForUpdate(1L, 10L, 200L)).thenReturn(Optional.of(receiptEntity));
        when(invoiceRepo.findByTenantIdAndCompanyIdAndGoodsReceiptId(1L, 10L, 200L)).thenReturn(Optional.empty());
        when(invoiceRepo.saveAndFlush(any(PurchaseInvoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(taxRateService.findActive(eq(1L), eq(10L), eq("VAT"), any()))
                .thenReturn(new TaxRateService.TaxRate(1L, "VAT", "VAT", new BigDecimal("13"), "TAXABLE",
                        LocalDate.of(2020, 1, 1), null));

        FastMatchPoRequest request = new FastMatchPoRequest(
                100L, "INV-FM-2", LocalDate.of(2026, 12, 10), LocalDate.of(2027, 1, 10),
                5L, "CH-1", "Fast match notes", true,
                List.of(new FastMatchPoRequest.Line(
                        1, new BigDecimal("10"), new BigDecimal("2"),
                        "FM-01", LocalDate.of(2026, 2, 1), LocalDate.of(2028, 2, 1))));

        PurchaseInvoiceResponse invResp = service.fastMatchPurchaseOrder(1L, 10L, request, "user1");

        ArgumentCaptor<CreateGoodsReceiptRequest> grnCap = ArgumentCaptor.forClass(CreateGoodsReceiptRequest.class);
        verify(goodsReceiptService).record(eq(1L), eq(10L), grnCap.capture(), eq("user1"));
        assertThat(grnCap.getValue().lines().get(0).freeQty()).isEqualByComparingTo("2");
        assertThat(grnCap.getValue().lines().get(0).batchNumber()).isEqualTo("FM-01");

        assertThat(invResp.subtotalAmount()).isEqualByComparingTo("1000.0000");
        assertThat(invResp.taxAmount()).isEqualByComparingTo("130.0000");
        assertThat(invResp.lines().get(0).freeQty()).isEqualByComparingTo("2.000000");
        assertThat(invResp.lines().get(0).batchNumber()).isEqualTo("FM-01");
        assertThat(invResp.lines().get(0).expiryDate()).isEqualTo(LocalDate.of(2028, 2, 1));
    }
}
