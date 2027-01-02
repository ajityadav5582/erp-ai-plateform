package com.erp.business.procurement.shared.context;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.supplier.SupplierService;
import com.erp.business.inventory.interfaces.tax.TaxRateService;
import com.erp.business.inventory.interfaces.unit.UnitService;
import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.business.procurement.goodsreceipt.GoodsReceiptServiceImpl;
import com.erp.business.procurement.goodsreceipt.domain.GoodsReceipt;
import com.erp.business.procurement.goodsreceipt.dto.CreateGoodsReceiptRequest;
import com.erp.business.procurement.goodsreceipt.infrastructure.persistence.GoodsReceiptLandedCostRepository;
import com.erp.business.procurement.goodsreceipt.infrastructure.persistence.GoodsReceiptRepository;
import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceRepository;
import com.erp.business.procurement.purchaseorder.PurchaseOrderAssembler;
import com.erp.business.procurement.purchaseorder.PurchaseOrderConversionServiceImpl;
import com.erp.business.procurement.purchaseorder.domain.PurchaseOrder;
import com.erp.business.procurement.purchaseorder.domain.PurchaseOrderLine;
import com.erp.business.procurement.purchaseorder.domain.PurchaseOrderStatus;
import com.erp.business.procurement.purchaseorder.dto.ConvertToPurchaseOrderRequest;
import com.erp.business.procurement.purchaseorder.dto.CreateDirectPurchaseOrderRequest;
import com.erp.business.procurement.purchaseorder.dto.PurchaseOrderResponse;
import com.erp.business.procurement.purchaseorder.infrastructure.persistence.PurchaseOrderRepository;
import com.erp.business.procurement.purchaserequisition.domain.PurchaseRequisition;
import com.erp.business.procurement.purchaserequisition.domain.PurchaseRequisitionLine;
import com.erp.business.procurement.purchaserequisition.domain.PurchaseRequisitionStatus;
import com.erp.business.procurement.purchaserequisition.domain.RequisitionPriority;
import com.erp.business.procurement.purchaserequisition.infrastructure.persistence.PurchaseRequisitionOrderLinkRepository;
import com.erp.business.procurement.purchaserequisition.infrastructure.persistence.PurchaseRequisitionRepository;
import com.erp.business.procurement.shared.domain.DocumentSequence;
import com.erp.business.procurement.shared.infrastructure.persistence.ProcurementDocumentSequenceRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.FiscalYearOperationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProcurementFiscalYearPropagationTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;

    @Mock private PurchaseOrderRepository orderRepository;
    @Mock private PurchaseRequisitionRepository requisitionRepository;
    @Mock private PurchaseRequisitionOrderLinkRepository orderLinkRepository;
    @Mock private ProcurementDocumentSequenceRepository sequenceRepository;
    @Mock private UnitService unitService;
    @Mock private ItemService itemService;
    @Mock private SupplierService supplierService;
    @Mock private WarehouseService warehouseService;
    @Mock private TaxRateService taxRateService;
    @Mock private BusinessContextAccessor context;

    @Mock private GoodsReceiptRepository receiptRepository;
    @Mock private PurchaseInvoiceRepository invoiceRepository;
    @Mock private StockMovementService stockMovementService;
    @Mock private GoodsReceiptLandedCostRepository landedCostRepository;
    @Mock private ApplicationEventPublisher events;

    @Test
    @DisplayName("Direct Purchase Order saves fiscalYearId from active BusinessContextAccessor")
    void createDirectPo_savesFiscalYearIdFromContext() {
        PurchaseOrderConversionServiceImpl service = new PurchaseOrderConversionServiceImpl(
                orderRepository, requisitionRepository, orderLinkRepository, sequenceRepository,
                new PurchaseOrderAssembler(), unitService, itemService, supplierService, warehouseService, taxRateService,
                context);

        when(context.findFiscalYearId()).thenReturn(77L);
        when(context.resolveSequenceBranchId(COMPANY_ID, 3L, false)).thenReturn(3L);
        when(sequenceRepository.findForUpdate(eq(TENANT_ID), eq(COMPANY_ID), eq(3L), eq("PURCHASE_ORDER"), any()))
                .thenReturn(Optional.of(DocumentSequence.startAt(TENANT_ID, COMPANY_ID, 3L, "PURCHASE_ORDER", "2082/83", 0L)));
        when(unitService.findByCode("PCS")).thenReturn(Optional.of(mock(UnitService.UnitResponse.class)));
        when(orderRepository.saveAndFlush(any(PurchaseOrder.class))).thenAnswer(inv -> {
            PurchaseOrder po = inv.getArgument(0);
            ReflectionTestUtils.setField(po, "id", 501L);
            return po;
        });

        CreateDirectPurchaseOrderRequest req = new CreateDirectPurchaseOrderRequest(
                20L, "SUP-20", "Supplier 20", LocalDate.of(2025, 9, 10), null,
                3L, null, null, null, "NPR", null, null,
                List.of(new CreateDirectPurchaseOrderRequest.Line(
                        101L, "SKU-1", "Widget", "PCS", 1L,
                        new BigDecimal("5"), new BigDecimal("100.00"),
                        BigDecimal.ZERO, new BigDecimal("13.00"), null, null)));

        PurchaseOrderResponse response = service.createDirect(TENANT_ID, COMPANY_ID, req, "buyer1");

        assertThat(response.fiscalYearId()).isEqualTo(77L);
    }

    @Test
    @DisplayName("Converting Purchase Requisition prefers active header fiscalYearId over stale requisition fiscalYearId")
    void convertRequisition_prefersActiveContextFiscalYearOverStaleRequisition() {
        PurchaseOrderConversionServiceImpl service = new PurchaseOrderConversionServiceImpl(
                orderRepository, requisitionRepository, orderLinkRepository, sequenceRepository,
                new PurchaseOrderAssembler(), unitService, itemService, supplierService, warehouseService, taxRateService,
                context);

        PurchaseRequisition requisition = PurchaseRequisition.draft(
                "PR-000001", 3L, 1L, LocalDate.of(2025, 9, 5), null,
                RequisitionPriority.NORMAL, "NPR", 55L, null);
        requisition.assignScope(TENANT_ID, COMPANY_ID);
        ReflectionTestUtils.setField(requisition, "id", 300L);
        PurchaseRequisitionLine reqLine = PurchaseRequisitionLine.create(
                1, 101L, "SKU-1", "Widget", "PCS", 1L,
                new BigDecimal("4"), new BigDecimal("100.00"), new BigDecimal("13.00"), null);
        ReflectionTestUtils.setField(reqLine, "id", 301L);
        ReflectionTestUtils.setField(reqLine, "approvedQuantity", new BigDecimal("4"));
        requisition.addLine(reqLine);
        ReflectionTestUtils.setField(requisition, "status", PurchaseRequisitionStatus.APPROVED);

        when(requisitionRepository.findByIdForUpdate(TENANT_ID, COMPANY_ID, 300L)).thenReturn(Optional.of(requisition));
        when(orderRepository.findByTenantIdAndCompanyIdAndSourcePurchaseRequisitionId(TENANT_ID, COMPANY_ID, 300L))
                .thenReturn(Optional.empty());
        UnitService.UnitResponse pcsUnit = mock(UnitService.UnitResponse.class);
        when(pcsUnit.getIsActive()).thenReturn(true);
        when(unitService.findByCode("PCS")).thenReturn(Optional.of(pcsUnit));
        when(context.findFiscalYearId()).thenReturn(77L);
        when(context.resolveSequenceBranchId(COMPANY_ID, 3L, false)).thenReturn(3L);
        when(sequenceRepository.findForUpdate(eq(TENANT_ID), eq(COMPANY_ID), eq(3L), eq("PURCHASE_ORDER"), any()))
                .thenReturn(Optional.of(DocumentSequence.startAt(TENANT_ID, COMPANY_ID, 3L, "PURCHASE_ORDER", "2082/83", 0L)));
        when(orderRepository.saveAndFlush(any(PurchaseOrder.class))).thenAnswer(inv -> {
            PurchaseOrder po = inv.getArgument(0);
            ReflectionTestUtils.setField(po, "id", 503L);
            for (PurchaseOrderLine l : po.getLines()) {
                ReflectionTestUtils.setField(l, "id", 5031L);
            }
            return po;
        });

        ConvertToPurchaseOrderRequest req = new ConvertToPurchaseOrderRequest(
                300L, 20L, "SUP-20", "Supplier 20", null, null);

        PurchaseOrderResponse response = service.convert(TENANT_ID, COMPANY_ID, req, "buyer1");

        assertThat(response.fiscalYearId()).isEqualTo(77L);
    }

    @Test
    @DisplayName("Goods Receipt uses active header fiscalYearId even when source PO had an older fiscalYearId")
    void recordGoodsReceipt_prefersActiveContextFiscalYearOverStaleOrder() {
        GoodsReceiptServiceImpl service = new GoodsReceiptServiceImpl(
                receiptRepository, invoiceRepository, orderRepository, sequenceRepository,
                unitService, warehouseService, stockMovementService, landedCostRepository, events,
                context);

        PurchaseOrder order = PurchaseOrder.directDraft(
                "PO-000500", LocalDate.of(2025, 9, 10), 20L, "SUP-20", "Supplier 20",
                "NPR", 55L, 3L, null, null);
        order.assignScope(TENANT_ID, COMPANY_ID);
        ReflectionTestUtils.setField(order, "id", 500L);
        PurchaseOrderLine poLine = PurchaseOrderLine.create(
                1, 101L, "SKU-1", "Widget", "PCS", 1L,
                new BigDecimal("5"), new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("13.00"), null);
        ReflectionTestUtils.setField(poLine, "id", 5001L);
        order.addLine(poLine);
        ReflectionTestUtils.setField(order, "status", PurchaseOrderStatus.APPROVED);

        when(orderRepository.findByIdForUpdate(TENANT_ID, COMPANY_ID, 500L)).thenReturn(Optional.of(order));
        UnitService.UnitResponse pcsUnit = mock(UnitService.UnitResponse.class);
        when(pcsUnit.getIsActive()).thenReturn(true);
        when(unitService.findByCode("PCS")).thenReturn(Optional.of(pcsUnit));
        when(warehouseService.validateWarehouse(9L)).thenReturn(true);
        when(context.findFiscalYearId()).thenReturn(77L);
        when(context.resolveSequenceBranchId(COMPANY_ID, 3L, false)).thenReturn(3L);
        when(sequenceRepository.findForUpdate(eq(TENANT_ID), eq(COMPANY_ID), eq(3L), eq("GOODS_RECEIPT"), any()))
                .thenReturn(Optional.of(DocumentSequence.startAt(TENANT_ID, COMPANY_ID, 3L, "GOODS_RECEIPT", "2082/83", 0L)));
        when(receiptRepository.saveAndFlush(any(GoodsReceipt.class))).thenAnswer(inv -> {
            GoodsReceipt grn = inv.getArgument(0);
            ReflectionTestUtils.setField(grn, "id", 600L);
            return grn;
        });

        CreateGoodsReceiptRequest req = new CreateGoodsReceiptRequest(
                500L, LocalDate.of(2025, 9, 12), 9L, null, null);

        var response = service.record(TENANT_ID, COMPANY_ID, req, "storekeeper");

        assertThat(response.fiscalYearId()).isEqualTo(77L);
        ArgumentCaptor<GoodsReceipt> savedCaptor = ArgumentCaptor.forClass(GoodsReceipt.class);
        verify(receiptRepository).saveAndFlush(savedCaptor.capture());
        assertThat(savedCaptor.getValue().getFiscalYearId()).isEqualTo(77L);
    }

    @Test
    @DisplayName("Goods Receipt rejects missing fiscalYearId instead of falling back to older PO fiscalYearId")
    void recordGoodsReceipt_withoutContext_rejectsMissingFiscalYear() {
        GoodsReceiptServiceImpl service = new GoodsReceiptServiceImpl(
                receiptRepository, invoiceRepository, orderRepository, sequenceRepository,
                unitService, warehouseService, stockMovementService, landedCostRepository, events,
                context);

        PurchaseOrder order = PurchaseOrder.directDraft(
                "PO-000501", LocalDate.of(2025, 9, 10), 20L, "SUP-20", "Supplier 20",
                "NPR", 55L, 3L, null, null);
        order.assignScope(TENANT_ID, COMPANY_ID);
        ReflectionTestUtils.setField(order, "id", 501L);
        PurchaseOrderLine poLine = PurchaseOrderLine.create(
                1, 101L, "SKU-1", "Widget", "PCS", 1L,
                new BigDecimal("5"), new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("13.00"), null);
        ReflectionTestUtils.setField(poLine, "id", 5002L);
        order.addLine(poLine);
        ReflectionTestUtils.setField(order, "status", PurchaseOrderStatus.APPROVED);

        when(orderRepository.findByIdForUpdate(TENANT_ID, COMPANY_ID, 501L)).thenReturn(Optional.of(order));
        UnitService.UnitResponse pcsUnit = mock(UnitService.UnitResponse.class);
        when(pcsUnit.getIsActive()).thenReturn(true);
        when(unitService.findByCode("PCS")).thenReturn(Optional.of(pcsUnit));
        when(warehouseService.validateWarehouse(9L)).thenReturn(true);
        when(context.findFiscalYearId()).thenReturn(null);

        CreateGoodsReceiptRequest req = new CreateGoodsReceiptRequest(
                501L, LocalDate.of(2025, 9, 12), 9L, null, null);

        assertThatThrownBy(() -> service.record(TENANT_ID, COMPANY_ID, req, "storekeeper"))
                .isInstanceOf(FiscalYearOperationException.class);
    }
}
