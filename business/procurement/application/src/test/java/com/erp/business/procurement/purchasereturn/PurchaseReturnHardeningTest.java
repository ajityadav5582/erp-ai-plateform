package com.erp.business.procurement.purchasereturn;

import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.business.procurement.goodsreceipt.infrastructure.persistence.GoodsReceiptRepository;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoice;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceLine;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseTaxCategory;
import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceRepository;
import com.erp.business.procurement.purchasereturn.domain.PurchaseReturn;
import com.erp.business.procurement.purchasereturn.domain.PurchaseReturnStatus;
import com.erp.business.procurement.purchasereturn.dto.CreatePurchaseReturnRequest;
import com.erp.business.procurement.purchasereturn.dto.PurchaseReturnResponse;
import com.erp.business.procurement.purchasereturn.dto.ReturnableLineResponse;
import com.erp.business.procurement.purchasereturn.infrastructure.persistence.PurchaseReturnLineRepository;
import com.erp.business.procurement.purchasereturn.infrastructure.persistence.PurchaseReturnRepository;
import com.erp.business.procurement.shared.domain.DocumentSequence;
import com.erp.business.procurement.shared.infrastructure.persistence.ProcurementDocumentSequenceRepository;
import com.erp.business.procurement.supplierpayment.domain.SupplierPayment;
import com.erp.business.procurement.supplierpayment.infrastructure.persistence.SupplierPaymentRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchAccessEvaluator;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.CurrentBranchProvider;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.security.annotation.RequiresPermission;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchaseReturnHardeningTest {

    @Mock private PurchaseReturnRepository returnRepository;
    @Mock private PurchaseReturnLineRepository returnLineRepository;
    @Mock private PurchaseInvoiceRepository invoiceRepository;
    @Mock private GoodsReceiptRepository receiptRepository;
    @Mock private ProcurementDocumentSequenceRepository sequenceRepository;
    @Mock private StockMovementService stockMovementService;
    @Mock private WarehouseService warehouseService;
    @Mock private BusinessContextAccessor context;
    @Mock private SupplierPaymentRepository supplierPaymentRepository;
    @Mock private BranchAccessEvaluator branchAccessEvaluator;

    private PurchaseReturnServiceImpl service;

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(context.findFiscalYearId()).thenReturn(100L);
        org.mockito.Mockito.lenient().when(context.resolveSequenceBranchId(COMPANY_ID, 5L, false)).thenReturn(5L);
        service = new PurchaseReturnServiceImpl(
                returnRepository,
                returnLineRepository,
                invoiceRepository,
                receiptRepository,
                sequenceRepository,
                stockMovementService,
                warehouseService,
                new PurchaseReturnMapper(),
                context,
                supplierPaymentRepository,
                null
        );
        service.setBranchScopeGuard(new BranchScopeGuard(new CurrentBranchProvider(), branchAccessEvaluator));
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    void createReturnOnDirectInvoiceWithExplicitWarehouseAndFormattedSequenceSucceeds() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));

        PurchaseInvoice invoice = PurchaseInvoice.direct(
                "INV-DIRECT-1",
                LocalDate.of(2026, 3, 1),
                null,
                50L,
                "SUP-50",
                "Direct Supplier",
                "NPR",
                5L,
                100L,
                "Direct bill"
        );
        invoice.assignScope(TENANT_ID, COMPANY_ID);
        ReflectionTestUtils.setField(invoice, "id", 200L);
        PurchaseInvoiceLine invLine = PurchaseInvoiceLine.direct(
                1, 700L, "ITM-700", "Router", "PCS",
                new BigDecimal("10"), new BigDecimal("1000"), BigDecimal.ZERO, new BigDecimal("13.00"), "Router"
        );
        invLine.calculateTax(PurchaseTaxCategory.TAXABLE, new BigDecimal("1000"), new BigDecimal("10"),
                new BigDecimal("13.00"), false, BigDecimal.ZERO);
        invoice.addLine(invLine);
        ReflectionTestUtils.setField(invLine, "id", 2001L);

        WarehouseService.WarehouseResponse warehouse = mock(WarehouseService.WarehouseResponse.class);
        when(warehouse.getBranchId()).thenReturn(5L);
        when(warehouse.getIsActive()).thenReturn(true);
        when(warehouse.getCode()).thenReturn("WH-KTM");
        when(warehouse.getName()).thenReturn("Kathmandu Main WH");

        when(invoiceRepository.findWithLinesByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 200L))
                .thenReturn(Optional.of(invoice));
        when(warehouseService.findById(88L)).thenReturn(Optional.of(warehouse));
        when(returnLineRepository.sumReturnedQuantitiesByInvoiceId(TENANT_ID, COMPANY_ID, 200L))
                .thenReturn(List.of());
        when(sequenceRepository.findForUpdate(eq(TENANT_ID), eq(COMPANY_ID), eq(5L), eq("PURCHASE_RETURN"), anyString()))
                .thenReturn(Optional.empty());
        when(returnRepository.findAllDebitNoteNumbers(TENANT_ID, COMPANY_ID))
                .thenReturn(List.of("DN00004-HO-82/83", "DN-00002", "MALFORMED"));
        when(sequenceRepository.save(any(DocumentSequence.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(returnRepository.save(any(PurchaseReturn.class)))
                .thenAnswer(inv -> {
                    PurchaseReturn pr = inv.getArgument(0);
                    ReflectionTestUtils.setField(pr, "id", 300L);
                    return pr;
                });

        CreatePurchaseReturnRequest req = new CreatePurchaseReturnRequest(
                200L,
                88L,
                LocalDate.of(2026, 3, 5),
                "Defective / Damaged Goods",
                "Damaged casing",
                List.of(new CreatePurchaseReturnRequest.LineRequest(
                        2001L, 700L, new BigDecimal("2"), null, null, null, null))
        );

        PurchaseReturnResponse resp = service.createReturn(TENANT_ID, COMPANY_ID, req);

        assertThat(resp.id()).isEqualTo(300L);
        assertThat(resp.branchId()).isEqualTo(5L);
        assertThat(resp.warehouseId()).isEqualTo(88L);
        assertThat(resp.warehouseName()).isEqualTo("Kathmandu Main WH");
        assertThat(resp.debitNoteNumber()).startsWith("DN00005-HO-");
        assertThat(resp.subtotalAmount()).isEqualByComparingTo("2000.0000");
        assertThat(resp.taxAmount()).isEqualByComparingTo("260.0000");
        assertThat(resp.totalAmount()).isEqualByComparingTo("2260.0000");
    }

    @Test
    void createReturnRejectsInactiveOrWrongBranchWarehouse() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));

        PurchaseInvoice invoice = PurchaseInvoice.direct(
                "INV-DIRECT-2", LocalDate.now(), null, 50L, "SUP-50", "Supplier", "NPR", 5L, 100L, null);
        invoice.assignScope(TENANT_ID, COMPANY_ID);
        ReflectionTestUtils.setField(invoice, "id", 201L);

        WarehouseService.WarehouseResponse inactiveWh = mock(WarehouseService.WarehouseResponse.class);
        when(inactiveWh.getIsActive()).thenReturn(false);
        when(inactiveWh.getName()).thenReturn("Closed WH");

        when(invoiceRepository.findWithLinesByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 201L))
                .thenReturn(Optional.of(invoice));
        when(warehouseService.findById(99L)).thenReturn(Optional.of(inactiveWh));

        CreatePurchaseReturnRequest req = new CreatePurchaseReturnRequest(
                201L, 99L, LocalDate.now(), "Defective / Damaged Goods", null,
                List.of(new CreatePurchaseReturnRequest.LineRequest(1L, 700L, BigDecimal.ONE, null, null, null, null))
        );

        assertThatThrownBy(() -> service.createReturn(TENANT_ID, COMPANY_ID, req))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("inactive");
    }

    @Test
    void listAndSearchFailClosedWithoutBranchForNonOwnersAndSupportStatusWithSearch() {
        BranchContext.setScope(new BranchContext.BranchScope(null, Set.of(5L), false));
        PageRequest pageable = PageRequest.of(0, 20);

        assertThatThrownBy(() -> service.listReturns(TENANT_ID, COMPANY_ID, pageable))
                .isInstanceOf(MissingBranchContextException.class);

        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));
        when(returnRepository.searchByTermAndStatusAndBranchOrNull(
                TENANT_ID, COMPANY_ID, PurchaseReturnStatus.DRAFT, "Alpha", 5L, pageable))
                .thenReturn(new PageImpl<>(List.of()));

        Page<PurchaseReturnResponse> result = service.searchReturns(
                TENANT_ID, COMPANY_ID, PurchaseReturnStatus.DRAFT, "Alpha", pageable);

        assertThat(result).isEmpty();
        verify(returnRepository).searchByTermAndStatusAndBranchOrNull(
                TENANT_ID, COMPANY_ID, PurchaseReturnStatus.DRAFT, "Alpha", 5L, pageable);
    }

    @Test
    void getReturnableLinesEnforcesBranchIsolation() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));

        PurchaseInvoice otherBranchInvoice = PurchaseInvoice.direct(
                "INV-B9", LocalDate.now(), null, 50L, "SUP-50", "Supplier", "NPR", 9L, 100L, null);
        otherBranchInvoice.assignScope(TENANT_ID, COMPANY_ID);
        ReflectionTestUtils.setField(otherBranchInvoice, "id", 209L);

        when(invoiceRepository.findWithLinesByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 209L))
                .thenReturn(Optional.of(otherBranchInvoice));

        assertThatThrownBy(() -> service.getReturnableLinesForInvoice(TENANT_ID, COMPANY_ID, 209L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);

        BranchContext.setScope(new BranchContext.BranchScope(9L, Set.of(9L), false));
        when(returnLineRepository.sumReturnedQuantitiesByInvoiceId(TENANT_ID, COMPANY_ID, 209L))
                .thenReturn(List.of());
        List<ReturnableLineResponse> lines = service.getReturnableLinesForInvoice(TENANT_ID, COMPANY_ID, 209L);
        assertThat(lines).isEmpty();

        PurchaseInvoice nullBranchInvoice = PurchaseInvoice.direct(
                "INV-NULL", LocalDate.now(), null, 50L, "SUP-50", "Supplier", "NPR", null, 100L, null);
        nullBranchInvoice.assignScope(TENANT_ID, COMPANY_ID);
        ReflectionTestUtils.setField(nullBranchInvoice, "id", 210L);
        when(invoiceRepository.findWithLinesByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 210L))
                .thenReturn(Optional.of(nullBranchInvoice));

        BranchContext.setScope(new BranchContext.BranchScope(null, Set.of(5L), false));
        assertThatThrownBy(() -> service.getReturnableLinesForInvoice(TENANT_ID, COMPANY_ID, 210L))
                .isInstanceOf(MissingBranchContextException.class);
    }

    @Test
    void retryStockPostIsTransactionalAndPermissionProtected() throws NoSuchMethodException {
        Method method = PurchaseReturnServiceImpl.class.getMethod(
                "retryStockPost", Long.class, Long.class, Long.class);
        assertThat(method.getAnnotation(Transactional.class)).isNotNull();
        assertThat(method.getAnnotation(RequiresPermission.class)).isNotNull();
    }

    @Test
    void postReturnStampsBranchAndFiscalYearOnAdvanceCredit() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));

        PurchaseInvoice invoice = PurchaseInvoice.direct(
                "INV-PAID", LocalDate.now(), null, 50L, "SUP-50", "Alpha Traders", "NPR", 5L, 100L, null);
        invoice.assignScope(TENANT_ID, COMPANY_ID);
        ReflectionTestUtils.setField(invoice, "id", 200L);
        PurchaseInvoiceLine invLine = PurchaseInvoiceLine.direct(
                1, 700L, "ITM-1", "Item", "PCS",
                BigDecimal.TEN, new BigDecimal("500"), BigDecimal.ZERO, BigDecimal.ZERO, "Item");
        invLine.calculateTax(PurchaseTaxCategory.NON_TAXABLE, new BigDecimal("500"), BigDecimal.TEN,
                BigDecimal.ZERO, false, BigDecimal.ZERO);
        invoice.addLine(invLine);

        PurchaseReturn pr = PurchaseReturn.draft(
                "DN00010-HO-82/83", invoice, 88L, "WH-1", "Main", LocalDate.now(), "2083-01-01", "Damaged", null);
        pr.assignScope(TENANT_ID, COMPANY_ID);
        ReflectionTestUtils.setField(pr, "id", 310L);
        pr.addLine(com.erp.business.procurement.purchasereturn.domain.PurchaseReturnLine.create(
                1, 1L, 700L, "ITM-1", "Item", "PCS",
                new BigDecimal("2"), new BigDecimal("500"), PurchaseTaxCategory.NON_TAXABLE, BigDecimal.ZERO, null));

        // Zero outstanding balance simulates already settled invoice -> advance credit created
        ReflectionTestUtils.setField(invoice, "balanceAmount", BigDecimal.ZERO);

        when(returnRepository.findByIdForUpdate(TENANT_ID, COMPANY_ID, 310L)).thenReturn(Optional.of(pr));
        when(invoiceRepository.findByIdForUpdate(TENANT_ID, COMPANY_ID, 200L)).thenReturn(Optional.of(invoice));
        when(returnRepository.save(any(PurchaseReturn.class))).thenReturn(pr);
        when(returnRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 310L)).thenReturn(Optional.of(pr));
        when(returnRepository.findWithLinesByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 310L)).thenReturn(Optional.of(pr));
        when(context.findFiscalYearId()).thenReturn(100L);

        service.postReturn(TENANT_ID, COMPANY_ID, 310L);

        ArgumentCaptor<SupplierPayment> captor = ArgumentCaptor.forClass(SupplierPayment.class);
        verify(supplierPaymentRepository).save(captor.capture());
        assertThat(captor.getValue().getBranchId()).isEqualTo(5L);
        assertThat(captor.getValue().getFiscalYearId()).isEqualTo(100L);
    }
}
