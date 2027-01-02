package com.erp.business.procurement.purchasereturn;

import com.erp.business.inventory.interfaces.stock.StockMovementBatchResponse;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.business.procurement.goodsreceipt.domain.StockPostStatus;
import com.erp.business.procurement.goodsreceipt.infrastructure.persistence.GoodsReceiptRepository;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoice;
import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceRepository;
import com.erp.business.procurement.purchasereturn.domain.PurchaseReturn;
import com.erp.business.procurement.purchasereturn.domain.PurchaseReturnLine;
import com.erp.business.procurement.purchasereturn.domain.PurchaseReturnStatus;
import com.erp.business.procurement.purchasereturn.dto.CreatePurchaseReturnRequest;
import com.erp.business.procurement.purchasereturn.dto.PurchaseReturnResponse;
import com.erp.business.procurement.purchasereturn.dto.ReturnDecisionRequest;
import com.erp.business.procurement.purchasereturn.infrastructure.persistence.PurchaseReturnLineRepository;
import com.erp.business.procurement.purchasereturn.infrastructure.persistence.PurchaseReturnRepository;
import com.erp.business.procurement.shared.domain.DocumentSequence;
import com.erp.business.procurement.shared.infrastructure.persistence.ProcurementDocumentSequenceRepository;
import com.erp.business.procurement.supplierpayment.domain.SupplierPayment;
import com.erp.business.procurement.supplierpayment.domain.SupplierPaymentStatus;
import com.erp.business.procurement.supplierpayment.infrastructure.persistence.SupplierPaymentRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.shared.event.PurchaseReturnPostedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PurchaseReturnAdvanceCreditTest {

    @Mock
    private PurchaseReturnRepository returnRepository;
    @Mock
    private PurchaseReturnLineRepository returnLineRepository;
    @Mock
    private PurchaseInvoiceRepository invoiceRepository;
    @Mock
    private GoodsReceiptRepository receiptRepository;
    @Mock
    private ProcurementDocumentSequenceRepository sequenceRepository;
    @Mock
    private StockMovementService stockMovementService;
    @Mock
    private WarehouseService warehouseService;
    @Mock
    private PurchaseReturnMapper returnMapper;
    @Mock
    private BusinessContextAccessor context;
    @Mock
    private SupplierPaymentRepository supplierPaymentRepository;

    @InjectMocks
    private PurchaseReturnServiceImpl returnService;

    private final Long tenantId = 1L;
    private final Long companyId = 10L;

    @org.junit.jupiter.api.BeforeEach
    void setUpFiscalYear() {
        org.mockito.Mockito.lenient().when(context.findFiscalYearId()).thenReturn(99L);
    }

    @Test
    @DisplayName("postReturn on fully paid invoice converts Debit Note amount into supplier advance credit")
    void postReturn_onFullyPaidInvoice_createsSupplierAdvanceCredit() {
        Long returnId = 100L;
        Long invoiceId = 200L;

        PurchaseReturn purchaseReturn = mock(PurchaseReturn.class);
        when(purchaseReturn.getId()).thenReturn(returnId);
        when(purchaseReturn.getPurchaseInvoiceId()).thenReturn(invoiceId);
        when(purchaseReturn.getStatus()).thenReturn(PurchaseReturnStatus.APPROVED);
        when(purchaseReturn.getTotalAmount()).thenReturn(new BigDecimal("5000.00"));
        when(purchaseReturn.getDebitNoteNumber()).thenReturn("DN-0001");
        when(purchaseReturn.getSupplierId()).thenReturn(50L);
        when(purchaseReturn.getSupplierCode()).thenReturn("SUP-50");
        when(purchaseReturn.getSupplierName()).thenReturn("Alpha Traders");
        when(purchaseReturn.getCurrency()).thenReturn("NPR");

        when(returnRepository.findByIdForUpdate(tenantId, companyId, returnId))
                .thenReturn(Optional.of(purchaseReturn));
        when(returnRepository.save(any(PurchaseReturn.class))).thenReturn(purchaseReturn);
        when(returnRepository.findWithLinesByTenantIdAndCompanyIdAndId(tenantId, companyId, returnId))
                .thenReturn(Optional.of(purchaseReturn));

        PurchaseInvoice invoice = mock(PurchaseInvoice.class);
        // Invoice was already paid, so current balance is ZERO
        when(invoice.getBalanceAmount()).thenReturn(BigDecimal.ZERO);
        when(invoice.getInvoiceNumber()).thenReturn("INV-PAID-01");
        when(invoiceRepository.findByIdForUpdate(tenantId, companyId, invoiceId))
                .thenReturn(Optional.of(invoice));

        StockMovementBatchResponse batchResp = mock(StockMovementBatchResponse.class);
        when(stockMovementService.postIssue(any(StockReceiptRequest.class))).thenReturn(batchResp);

        returnService.postReturn(tenantId, companyId, returnId);

        // Verify debit note applied to invoice
        verify(invoice).recordDebitNote(new BigDecimal("5000.00"));
        verify(invoiceRepository).save(invoice);

        // Verify supplier advance credit generated for the full 5000.00
        ArgumentCaptor<SupplierPayment> captor = ArgumentCaptor.forClass(SupplierPayment.class);
        verify(supplierPaymentRepository).save(captor.capture());

        SupplierPayment credit = captor.getValue();
        assertThat(credit.getPaymentNumber()).isEqualTo("ADV-DN-DN-0001");
        assertThat(credit.getSupplierId()).isEqualTo(50L);
        assertThat(credit.getAmount()).isEqualByComparingTo("5000.00");
        assertThat(credit.getUnallocatedAmount()).isEqualByComparingTo("5000.00");
        assertThat(credit.getStatus()).isEqualTo(SupplierPaymentStatus.POSTED);
        assertThat(credit.getReferenceNo()).isEqualTo("DN-DN-0001");
    }

    @Test
    @DisplayName("cancelReturn reverses invoice debit note and cancels generated advance credit")
    void cancelReturn_cancelsGeneratedAdvanceCredit() {
        Long returnId = 100L;
        Long invoiceId = 200L;

        PurchaseReturn purchaseReturn = mock(PurchaseReturn.class);
        when(purchaseReturn.getPurchaseInvoiceId()).thenReturn(invoiceId);
        when(purchaseReturn.getStatus()).thenReturn(PurchaseReturnStatus.POSTED);
        when(purchaseReturn.getTotalAmount()).thenReturn(new BigDecimal("5000.00"));
        when(purchaseReturn.getDebitNoteNumber()).thenReturn("DN-0001");

        when(returnRepository.findByIdForUpdate(tenantId, companyId, returnId))
                .thenReturn(Optional.of(purchaseReturn));
        when(returnRepository.save(any(PurchaseReturn.class))).thenReturn(purchaseReturn);

        PurchaseInvoice invoice = mock(PurchaseInvoice.class);
        when(invoiceRepository.findByIdForUpdate(tenantId, companyId, invoiceId))
                .thenReturn(Optional.of(invoice));

        SupplierPayment existingCredit = mock(SupplierPayment.class);
        when(supplierPaymentRepository.findByTenantIdAndCompanyIdAndReferenceNo(
                tenantId, companyId, "DN-DN-0001")).thenReturn(Optional.of(existingCredit));

        returnService.cancelReturn(tenantId, companyId, returnId, new ReturnDecisionRequest("Wrong return"));

        verify(invoice).reverseDebitNote(new BigDecimal("5000.00"));
        verify(existingCredit).cancel(any(), eq("Purchase return DN-0001 was cancelled"));
        verify(supplierPaymentRepository).save(existingCredit);
    }

    @Test
    @DisplayName("createReturn assigns active fiscalYearId from context when invoice fiscalYearId is null and blocks duplicate line over-return")
    void createReturn_assignsFiscalYearFromContext_andGuardsDuplicateLineQty() {
        PurchaseInvoice invoice = PurchaseInvoice.direct(
                "INV-DIRECT-1",
                LocalDate.of(2025, 9, 1),
                null,
                50L,
                "SUP-50",
                "Alpha Traders",
                "NPR",
                7L,
                null,
                null);
        invoice.assignScope(tenantId, companyId);
        ReflectionTestUtils.setField(invoice, "id", 200L);

        com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceLine invLine =
                com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceLine.direct(
                        1, 1001L, "SKU-1", "Widget", "PCS",
                        new BigDecimal("5"), new BigDecimal("100.00"),
                        BigDecimal.ZERO, new BigDecimal("13.00"), null);
        invLine.calculateTax(
                com.erp.business.procurement.purchaseinvoice.domain.PurchaseTaxCategory.TAXABLE,
                new BigDecimal("100.00"), new BigDecimal("5"), new BigDecimal("13.00"), false);
        ReflectionTestUtils.setField(invLine, "id", 3001L);
        invoice.addLine(invLine);

        when(invoiceRepository.findWithLinesByTenantIdAndCompanyIdAndId(tenantId, companyId, 200L))
                .thenReturn(Optional.of(invoice));
        when(context.findFiscalYearId()).thenReturn(99L);
        when(context.resolveSequenceBranchId(companyId, 7L, false)).thenReturn(7L);
        WarehouseService.WarehouseResponse wh = mock(WarehouseService.WarehouseResponse.class);
        when(wh.getCode()).thenReturn("WH-1");
        when(wh.getName()).thenReturn("Main WH");
        when(wh.getIsActive()).thenReturn(true);
        when(warehouseService.findById(11L)).thenReturn(Optional.of(wh));
        when(sequenceRepository.findForUpdate(eq(tenantId), eq(companyId), eq(7L), eq("PURCHASE_RETURN"), any()))
                .thenReturn(Optional.of(DocumentSequence.startAt(tenantId, companyId, 7L, "PURCHASE_RETURN", "2082/83", 0L)));
        when(returnLineRepository.sumReturnedQuantitiesByInvoiceId(tenantId, companyId, 200L))
                .thenReturn(List.of());
        when(returnRepository.save(any(PurchaseReturn.class))).thenAnswer(inv -> inv.getArgument(0));

        // Duplicate lines in same request exceeding invoiced qty 5 (3 + 3 = 6 > 5) must be rejected
        CreatePurchaseReturnRequest overReturnReq = new CreatePurchaseReturnRequest(
                200L, 11L, LocalDate.of(2025, 9, 5), "Defective", null,
                List.of(
                        new CreatePurchaseReturnRequest.LineRequest(3001L, 1001L, new BigDecimal("3"), null, null, null, null),
                        new CreatePurchaseReturnRequest.LineRequest(3001L, 1001L, new BigDecimal("3"), null, null, null, null)
                ));
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                returnService.createReturn(tenantId, companyId, overReturnReq))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("exceeds remaining returnable quantity");

        // Valid return gets fiscalYearId = 99L from context
        CreatePurchaseReturnRequest validReq = new CreatePurchaseReturnRequest(
                200L, 11L, LocalDate.of(2025, 9, 5), "Defective", null,
                List.of(new CreatePurchaseReturnRequest.LineRequest(3001L, 1001L, new BigDecimal("2"), null, null, null, null)));

        returnService.createReturn(tenantId, companyId, validReq);

        ArgumentCaptor<PurchaseReturn> savedCaptor = ArgumentCaptor.forClass(PurchaseReturn.class);
        verify(returnRepository).save(savedCaptor.capture());
        assertThat(savedCaptor.getValue().getFiscalYearId()).isEqualTo(99L);
        assertThat(savedCaptor.getValue().getBranchId()).isEqualTo(7L);
    }

    @Test
    @DisplayName("postReturn publishes PurchaseReturnPostedEvent with branchId")
    void postReturn_publishesEventWithBranchId() {
        ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
        PurchaseReturnServiceImpl serviceWithEvents = new PurchaseReturnServiceImpl(
                returnRepository, returnLineRepository, invoiceRepository, receiptRepository,
                sequenceRepository, stockMovementService, warehouseService, returnMapper,
                context, supplierPaymentRepository, eventPublisher);

        PurchaseReturn purchaseReturn = mock(PurchaseReturn.class);
        when(purchaseReturn.getId()).thenReturn(100L);
        when(purchaseReturn.getTenantId()).thenReturn(tenantId);
        when(purchaseReturn.getCompanyId()).thenReturn(companyId);
        when(purchaseReturn.getBranchId()).thenReturn(7L);
        when(purchaseReturn.getPurchaseInvoiceId()).thenReturn(200L);
        when(purchaseReturn.getStatus()).thenReturn(PurchaseReturnStatus.APPROVED);
        when(purchaseReturn.getTotalAmount()).thenReturn(new BigDecimal("1130.00"));
        when(purchaseReturn.getSubtotalAmount()).thenReturn(new BigDecimal("1000.00"));
        when(purchaseReturn.getTaxAmount()).thenReturn(new BigDecimal("130.00"));
        when(purchaseReturn.getDebitNoteNumber()).thenReturn("DN00001-HO-2082/83");
        when(purchaseReturn.getSupplierId()).thenReturn(50L);
        when(purchaseReturn.getSupplierCode()).thenReturn("SUP-50");
        when(purchaseReturn.getSupplierName()).thenReturn("Alpha Traders");

        when(returnRepository.findByIdForUpdate(tenantId, companyId, 100L)).thenReturn(Optional.of(purchaseReturn));
        when(returnRepository.save(any(PurchaseReturn.class))).thenReturn(purchaseReturn);
        when(returnRepository.findWithLinesByTenantIdAndCompanyIdAndId(tenantId, companyId, 100L))
                .thenReturn(Optional.of(purchaseReturn));

        PurchaseInvoice invoice = mock(PurchaseInvoice.class);
        when(invoice.getBalanceAmount()).thenReturn(new BigDecimal("2000.00"));
        when(invoiceRepository.findByIdForUpdate(tenantId, companyId, 200L)).thenReturn(Optional.of(invoice));
        when(stockMovementService.postIssue(any(StockReceiptRequest.class))).thenReturn(mock(StockMovementBatchResponse.class));
        when(context.findFiscalYearId()).thenReturn(99L);
        when(purchaseReturn.getFiscalYearId()).thenReturn(99L);

        serviceWithEvents.postReturn(tenantId, companyId, 100L);

        ArgumentCaptor<PurchaseReturnPostedEvent> eventCaptor = ArgumentCaptor.forClass(PurchaseReturnPostedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().branchId()).isEqualTo(7L);
        assertThat(eventCaptor.getValue().fiscalYearId()).isEqualTo(99L);
    }
}

