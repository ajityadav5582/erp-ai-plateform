package com.erp.business.sales.invoice;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.inventory.interfaces.tax.TaxRateService;
import com.erp.business.sales.customer.CustomerCreditService;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.sales.invoice.dto.CreateDirectSalesInvoiceRequest;
import com.erp.business.sales.invoice.dto.CreateInvoiceRequest;
import com.erp.business.sales.invoice.dto.InvoiceLineRequest;
import com.erp.business.sales.invoice.dto.SalesInvoiceResponse;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.invoice.mapper.SalesInvoiceMapper;
import com.erp.business.sales.invoice.mapper.TaxInvoiceMapper;
import com.erp.business.sales.salesorder.SalesOrderService;
import com.erp.business.sales.salesorder.dto.SalesOrderResponse;
import com.erp.business.sales.shared.numbering.SalesDocumentNumberService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erpai.integration.ird.outbox.service.IrdOutboxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SalesInvoiceDirectServiceTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;

    @Mock
    private SalesInvoiceRepository invoiceRepository;
    @Mock
    private SalesOrderService salesOrderService;
    @Mock
    private ItemService itemService;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private SalesInvoiceMapper invoiceMapper;
    @Mock
    private TaxInvoiceMapper taxInvoiceMapper;
    @Mock
    private SalesDocumentNumberService documentNumberService;
    @Mock
    private BusinessContextAccessor context;
    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private TaxRateService taxRateService;
    @Mock
    private IrdOutboxService irdOutboxService;
    @Mock
    private StockMovementService stockMovementService;
    @Mock
    private CustomerCreditService customerCreditService;

    private SalesInvoiceServiceImpl service;

    @BeforeEach
    @SuppressWarnings("deprecation")
    void setUp() {
        service = new SalesInvoiceServiceImpl(
                invoiceRepository,
                salesOrderService,
                itemService,
                customerRepository,
                invoiceMapper,
                taxInvoiceMapper,
                documentNumberService,
                context,
                companyRepository,
                taxRateService,
                irdOutboxService,
                stockMovementService,
                customerCreditService
        );
        lenient().when(context.getTenantId()).thenReturn(TENANT_ID);
        lenient().when(context.getCompanyId()).thenReturn(COMPANY_ID);
        lenient().when(context.getUserId()).thenReturn("test-user");
        lenient().when(documentNumberService.nextNumber(any(), any(), any(), any(), any())).thenReturn("INV-1001");
    }

    @Test
    @DisplayName("POS credit sale remains fully open on its sales invoice")
    void createPosInvoice_creditTenderLeavesInvoiceOpen() {
        SalesInvoice saved = createPosInvoiceWithTender("CREDIT", BigDecimal.ZERO, BigDecimal.ZERO, 51L);

        assertThat(saved.getPaidAmount()).isEqualByComparingTo("0.00");
        assertThat(saved.getBalanceAmount()).isEqualByComparingTo("100.00");
        assertThat(saved.getStatus()).isEqualTo(SalesInvoiceStatus.ISSUED);
    }

    @Test
    @DisplayName("POS credit sale preserves its branch scope on the issued open invoice")
    void createPosInvoice_creditTenderPreservesBranchScope() {
        SalesInvoice saved = createPosInvoiceWithTender("CREDIT", BigDecimal.ZERO, BigDecimal.ZERO, 53L);

        assertThat(saved.getBranchId()).isEqualTo(1L);
        assertThat(saved.getStatus()).isEqualTo(SalesInvoiceStatus.ISSUED);
        assertThat(saved.getBalanceAmount()).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName("POS split cash and credit sale leaves only the credit portion open")
    void createPosInvoice_splitCashAndCreditLeavesCreditBalanceOpen() {
        SalesInvoice saved = createPosInvoiceWithTender("SPLIT", new BigDecimal("35.00"), BigDecimal.ZERO, 52L);

        assertThat(saved.getPaidAmount()).isEqualByComparingTo("35.00");
        assertThat(saved.getBalanceAmount()).isEqualByComparingTo("65.00");
        assertThat(saved.getStatus()).isEqualTo(SalesInvoiceStatus.PARTIALLY_PAID);
    }

    private SalesInvoice createPosInvoiceWithTender(String paymentMethod, BigDecimal cash, BigDecimal digital,
                                                   Long posTransactionId) {
        ItemService.ItemResponse mockItem = mock(ItemService.ItemResponse.class);
        when(mockItem.getId()).thenReturn(101L);
        when(mockItem.getSku()).thenReturn("ITEM-01");
        when(mockItem.getName()).thenReturn("Test item");
        when(mockItem.getIsVatInclusive()).thenReturn(false);
        when(itemService.findById(101L)).thenReturn(Optional.of(mockItem));
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.empty());
        when(documentNumberService.nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), anyInt()))
                .thenReturn("SL-POS-" + posTransactionId);
        when(invoiceRepository.save(any(SalesInvoice.class))).thenAnswer(inv -> {
            SalesInvoice invoice = inv.getArgument(0);
            if (invoice.getId() == null) ReflectionTestUtils.setField(invoice, "id", 600L + posTransactionId);
            return invoice;
        });

        InvoiceLineRequest line = new InvoiceLineRequest(
                101L, "PCS", BigDecimal.ONE, new BigDecimal("100.00"),
                BigDecimal.ZERO, VatType.EXEMPT, BigDecimal.ZERO, "Test item");
        var request = new com.erp.business.sales.invoice.dto.CreatePosInvoiceRequest(
                posTransactionId, 701L, "C-701", "Test customer", null,
                LocalDate.now(), "POS test", List.of(line), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                1L, paymentMethod, cash, digital);

        service.createPosInvoice(TENANT_ID, COMPANY_ID, request);
        ArgumentCaptor<SalesInvoice> captor = ArgumentCaptor.forClass(SalesInvoice.class);
        verify(invoiceRepository, atLeastOnce()).save(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("createDirectInvoice creates, issues, decrements warehouse stock and enqueues to IRD")
    void createDirectInvoice_success_withStockMovement() {
        ItemService.ItemResponse mockItem = mock(ItemService.ItemResponse.class);
        when(mockItem.getId()).thenReturn(101L);
        when(mockItem.getSku()).thenReturn("TAP-01");
        when(mockItem.getName()).thenReturn("Brass Tap");
        when(mockItem.getIsStockable()).thenReturn(true);
        when(mockItem.getIsPurchasable()).thenReturn(true);
        when(mockItem.getItemType()).thenReturn("GOODS");
        when(mockItem.getIsVatInclusive()).thenReturn(false);
        when(itemService.findById(101L)).thenReturn(Optional.of(mockItem));

        when(invoiceRepository.save(any(SalesInvoice.class))).thenAnswer(inv -> {
            SalesInvoice invoice = inv.getArgument(0);
            if (invoice.getId() == null) {
                ReflectionTestUtils.setField(invoice, "id", 501L);
            }
            return invoice;
        });

        SalesInvoiceResponse mockResponse = mock(SalesInvoiceResponse.class);
        when(invoiceMapper.toResponse(any(SalesInvoice.class))).thenReturn(mockResponse);

        InvoiceLineRequest line = new InvoiceLineRequest(
                101L, "PCS", new BigDecimal("5.000000"), new BigDecimal("450.0000"),
                BigDecimal.ZERO, VatType.TAXABLE, new BigDecimal("13.00"), "Brass Tap 1/2"
        );

        CreateDirectSalesInvoiceRequest request = new CreateDirectSalesInvoiceRequest(
                null, "Walk-in Retail Buyer", "123456789", 5L,
                LocalDate.now(), LocalDate.now(), true, "CASH", "CASH-001", "Counter Cash Sale",
                List.of(line)
        );

        SalesInvoiceResponse result = service.createDirectInvoice(TENANT_ID, COMPANY_ID, request);
        assertThat(result).isNotNull();

        // Verify stock movement posted with reference SALES_INVOICE
        ArgumentCaptor<StockReceiptRequest> stockCaptor = ArgumentCaptor.forClass(StockReceiptRequest.class);
        verify(stockMovementService).postIssue(stockCaptor.capture());
        StockReceiptRequest capturedStock = stockCaptor.getValue();
        assertThat(capturedStock.referenceType()).isEqualTo("SALES_INVOICE");
        assertThat(capturedStock.referenceId()).isEqualTo(501L);
        assertThat(capturedStock.lines()).hasSize(1);
        assertThat(capturedStock.lines().get(0).warehouseId()).isEqualTo(5L);
        assertThat(capturedStock.lines().get(0).itemId()).isEqualTo(101L);
        assertThat(capturedStock.lines().get(0).quantity()).isEqualByComparingTo("5");

        // Verify IRD Outbox enqueue
        verify(irdOutboxService).enqueueSalesBill(eq(TENANT_ID), eq(COMPANY_ID), eq(501L), any(), any());

        // Verify payment settled since isSettled = true
        ArgumentCaptor<SalesInvoice> invoiceCaptor = ArgumentCaptor.forClass(SalesInvoice.class);
        verify(invoiceRepository, atLeastOnce()).save(invoiceCaptor.capture());
        SalesInvoice lastSaved = invoiceCaptor.getValue();
        assertThat(lastSaved.getStatus()).isEqualTo(SalesInvoiceStatus.PAID);
        assertThat(lastSaved.getBalanceAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("createDirectInvoice with unit price below min selling price floor throws IllegalArgumentException")
    void createDirectInvoice_belowMinSellingPriceFloor_throwsException() {
        ItemService.ItemResponse mockItem = mock(ItemService.ItemResponse.class);
        when(mockItem.getName()).thenReturn("Premium Pipe");
        when(mockItem.getIsVatInclusive()).thenReturn(false);
        // Floor price is 400.00
        when(mockItem.getMinSellingPrice()).thenReturn(new BigDecimal("400.00"));
        when(itemService.findById(102L)).thenReturn(Optional.of(mockItem));

        // Invoice attempts to sell at 350.00 (below 400.00 floor)
        InvoiceLineRequest line = new InvoiceLineRequest(
                102L, "PCS", new BigDecimal("1.000000"), new BigDecimal("350.0000"),
                BigDecimal.ZERO, VatType.TAXABLE, new BigDecimal("13.00"), "Below Floor Pipe"
        );

        CreateDirectSalesInvoiceRequest request = new CreateDirectSalesInvoiceRequest(
                null, "Bargain Buyer", null, 5L,
                LocalDate.now(), LocalDate.now(), false, null, null, "Below Floor Sale",
                List.of(line)
        );

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.createDirectInvoice(TENANT_ID, COMPANY_ID, request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("is below minimum selling price floor (400.00)");
    }

    @Test
    @DisplayName("createPosInvoice sets customerCode to WALK-IN for walk-in customer and marks invoice PAID")
    void createPosInvoice_walkIn_setsCustomerCodeAndMarksPaid() {
        ItemService.ItemResponse mockItem = mock(ItemService.ItemResponse.class);
        when(mockItem.getId()).thenReturn(101L);
        when(mockItem.getSku()).thenReturn("SAMOSA-01");
        when(mockItem.getName()).thenReturn("Samosa");
        when(mockItem.getIsVatInclusive()).thenReturn(false);
        when(itemService.findById(101L)).thenReturn(Optional.of(mockItem));

        when(documentNumberService.nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), anyInt()))
                .thenReturn("SL000001-HO-083/84");

        when(invoiceRepository.save(any(SalesInvoice.class))).thenAnswer(inv -> {
            SalesInvoice invoice = inv.getArgument(0);
            if (invoice.getId() == null) {
                ReflectionTestUtils.setField(invoice, "id", 601L);
            }
            return invoice;
        });

        InvoiceLineRequest line = new InvoiceLineRequest(
                101L, "PCS", new BigDecimal("2"), new BigDecimal("40.00"),
                BigDecimal.ZERO, VatType.TAXABLE, new BigDecimal("13.00"), "Samosa"
        );

        com.erp.business.sales.invoice.dto.CreatePosInvoiceRequest request =
                new com.erp.business.sales.invoice.dto.CreatePosInvoiceRequest(
                        50L, null, null, "Walk-in Customer", null,
                        LocalDate.now(), "POS order", List.of(line),
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 1L
                );

        service.createPosInvoice(TENANT_ID, COMPANY_ID, request);

        ArgumentCaptor<SalesInvoice> captor = ArgumentCaptor.forClass(SalesInvoice.class);
        verify(invoiceRepository, atLeastOnce()).save(captor.capture());
        SalesInvoice saved = captor.getValue();

        assertThat(saved.getCustomerCode()).isEqualTo("WALK-IN");
        assertThat(saved.getCustomerName()).isEqualTo("Walk-in Customer");
        assertThat(saved.getPosTransactionId()).isEqualTo(50L);
        assertThat(saved.getStatus()).isEqualTo(SalesInvoiceStatus.PAID);
        assertThat(saved.getBalanceAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(saved.getBranchId()).isEqualTo(1L);
        verify(irdOutboxService).enqueueSalesBill(eq(TENANT_ID), eq(COMPANY_ID), eq(601L), any(), any());
    }

    @Test
    @DisplayName("createPosInvoice skips credit limit re-validation and batch/serial allocation for completed POS sales")
    void createPosInvoice_skipsCreditLimitAndBatchAllocation() {
        var batchService = mock(com.erp.business.inventory.interfaces.batch.BatchSerialTrackingService.class);
        service.setBatchSerialTrackingService(batchService);

        ItemService.ItemResponse mockItem = mock(ItemService.ItemResponse.class);
        when(mockItem.getId()).thenReturn(101L);
        when(mockItem.getSku()).thenReturn("THALI-01");
        when(mockItem.getName()).thenReturn("Thali Set");
        when(mockItem.getIsVatInclusive()).thenReturn(false);
        when(itemService.findById(101L)).thenReturn(Optional.of(mockItem));
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.empty());
        when(documentNumberService.nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), anyInt()))
                .thenReturn("SL000010-HO-083/84");
        when(invoiceRepository.save(any(SalesInvoice.class))).thenAnswer(inv -> {
            SalesInvoice invoice = inv.getArgument(0);
            if (invoice.getId() == null) ReflectionTestUtils.setField(invoice, "id", 610L);
            return invoice;
        });

        InvoiceLineRequest line = new InvoiceLineRequest(
                101L, "PLT", BigDecimal.ONE, new BigDecimal("5000.00"),
                BigDecimal.ZERO, VatType.EXEMPT, BigDecimal.ZERO, "Thali Set");
        var request = new com.erp.business.sales.invoice.dto.CreatePosInvoiceRequest(
                710L, 701L, "C-701", "Customer1", null,
                LocalDate.now().minusDays(2), "POS credit retry", List.of(line),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                1L, "CREDIT", BigDecimal.ZERO, BigDecimal.ZERO);

        lenient().when(invoiceRepository.findMaxIssuedInvoiceDate(COMPANY_ID, 1L, null))
                .thenReturn(Optional.of(LocalDate.now()));

        service.createPosInvoice(TENANT_ID, COMPANY_ID, request);

        verify(customerCreditService, never()).validateCreditLimit(any(), any(), any(), any(), any());
        verify(batchService, never()).allocateOutbound(any());
        ArgumentCaptor<SalesInvoice> captor = ArgumentCaptor.forClass(SalesInvoice.class);
        verify(invoiceRepository, atLeastOnce()).save(captor.capture());
        SalesInvoice saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(SalesInvoiceStatus.ISSUED);
        assertThat(saved.getBalanceAmount()).isEqualByComparingTo("5000.00");
        assertThat(saved.getInvoiceDate()).isEqualTo(LocalDate.now().minusDays(2));
    }

    @Test
    @DisplayName("createPosInvoice applies discount, 10% service charge, and delivery charge to match POS totals")
    void createPosInvoice_hospitalityAdjustments_matchPosTransactionTotal() {
        com.erp.platform.identity.domain.Company vatCompany = mock(com.erp.platform.identity.domain.Company.class);
        when(vatCompany.isVatEffectiveAsOf(any())).thenReturn(true);
        when(vatCompany.isExciseSelfReleaseEnabled()).thenReturn(false);
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.of(vatCompany));

        ItemService.ItemResponse mockItem = mock(ItemService.ItemResponse.class);
        when(mockItem.getId()).thenReturn(102L);
        when(mockItem.getSku()).thenReturn("MOMO-01");
        when(mockItem.getName()).thenReturn("Chicken Momo");
        when(mockItem.getIsVatInclusive()).thenReturn(false);
        when(itemService.findById(102L)).thenReturn(Optional.of(mockItem));
        when(documentNumberService.nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), anyInt()))
                .thenReturn("SL000011-HO-083/84");
        when(invoiceRepository.save(any(SalesInvoice.class))).thenAnswer(inv -> {
            SalesInvoice invoice = inv.getArgument(0);
            if (invoice.getId() == null) ReflectionTestUtils.setField(invoice, "id", 611L);
            return invoice;
        });

        // Subtotal: 2200.00, Discount: 100.00 -> Net: 2100.00, SC (10%): 210.00 -> Taxable: 2310.00
        // VAT (13%): 300.30, Delivery: 50.00 -> Total: 2660.30
        InvoiceLineRequest line = new InvoiceLineRequest(
                102L, "PLT", new BigDecimal("2"), new BigDecimal("1100.00"),
                BigDecimal.ZERO, VatType.TAXABLE, new BigDecimal("13.00"), "Chicken Momo");
        var request = new com.erp.business.sales.invoice.dto.CreatePosInvoiceRequest(
                711L, 701L, "C-701", "Customer1", null,
                LocalDate.now(), "Hospitality CREDIT", List.of(line),
                new BigDecimal("100.00"), new BigDecimal("210.00"), new BigDecimal("50.00"),
                1L, "CREDIT", BigDecimal.ZERO, BigDecimal.ZERO);

        service.createPosInvoice(TENANT_ID, COMPANY_ID, request);

        ArgumentCaptor<SalesInvoice> captor = ArgumentCaptor.forClass(SalesInvoice.class);
        verify(invoiceRepository, atLeastOnce()).save(captor.capture());
        SalesInvoice saved = captor.getValue();
        assertThat(saved.getSubtotalAmount()).isEqualByComparingTo("2200.00");
        assertThat(saved.getTaxableAmount()).isEqualByComparingTo("2310.00");
        assertThat(saved.getVatAmount()).isEqualByComparingTo("300.30");
        assertThat(saved.getTotalAmount()).isEqualByComparingTo("2660.30");
        assertThat(saved.getPaidAmount()).isEqualByComparingTo("0.00");
        assertThat(saved.getBalanceAmount()).isEqualByComparingTo("2660.30");
        assertThat(saved.getStatus()).isEqualTo(SalesInvoiceStatus.ISSUED);
    }

    @Test
    @DisplayName("issueInvoice stamps batch/expiry/free_qty on sales_invoice_lines of the issued invoice")
    void issueInvoice_updatesLineBatchExpiryAndFreeQty() {
        var batchService = mock(com.erp.business.inventory.interfaces.batch.BatchSerialTrackingService.class);
        service.setBatchSerialTrackingService(batchService);

        ItemService.ItemResponse mockItem = mock(ItemService.ItemResponse.class);
        when(mockItem.getId()).thenReturn(301L);
        when(mockItem.getSku()).thenReturn("BATCH-ITEM");
        when(mockItem.getName()).thenReturn("Batch Tracked Soap");
        when(mockItem.getIsVatInclusive()).thenReturn(false);
        when(itemService.findById(301L)).thenReturn(Optional.of(mockItem));
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.empty());

        when(invoiceRepository.save(any(SalesInvoice.class))).thenAnswer(inv -> {
            SalesInvoice invoice = inv.getArgument(0);
            if (invoice.getId() == null) ReflectionTestUtils.setField(invoice, "id", 700L);
            return invoice;
        });

        SalesInvoiceResponse mockResponse = mock(SalesInvoiceResponse.class);
        when(invoiceMapper.toResponse(any(SalesInvoice.class))).thenReturn(mockResponse);

        InvoiceLineRequest line = new InvoiceLineRequest(
                301L, "PCS", new BigDecimal("10"), new BigDecimal("100"),
                BigDecimal.ZERO, VatType.TAXABLE, new BigDecimal("13"), "Batch Soap", false,
                BigDecimal.ZERO, null, null, new BigDecimal("2"));
        var createRequest = new CreateInvoiceRequest(200L, null, LocalDate.now(), null, null, List.of(line));

        SalesOrderResponse order = mock(SalesOrderResponse.class);
        when(order.id()).thenReturn(200L);
        when(order.soNumber()).thenReturn("SO-200");
        when(order.status()).thenReturn(com.erp.business.sales.salesorder.domain.SalesOrderStatus.CONFIRMED);
        when(order.customerId()).thenReturn(1L);
        when(order.customerCode()).thenReturn("C-1");
        when(order.customerName()).thenReturn("Buyer");
        when(order.customerPanNumber()).thenReturn("601234567");
        when(order.currency()).thenReturn("NPR");
        when(order.fiscalYearId()).thenReturn(1L);
        when(order.branchId()).thenReturn(1L);
        when(salesOrderService.getOrderById(TENANT_ID, COMPANY_ID, 200L)).thenReturn(order);

        service.createInvoice(TENANT_ID, COMPANY_ID, createRequest);

        ArgumentCaptor<SalesInvoice> draftCaptor = ArgumentCaptor.forClass(SalesInvoice.class);
        verify(invoiceRepository, atLeastOnce()).save(draftCaptor.capture());
        SalesInvoice draft = draftCaptor.getValue();
        ReflectionTestUtils.setField(draft, "id", 700L);

        when(invoiceRepository.findByTenantIdAndCompanyIdAndIdForUpdate(TENANT_ID, COMPANY_ID, 700L))
                .thenReturn(Optional.of(draft));
        when(documentNumberService.nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), anyInt()))
                .thenReturn("INV-700");
        when(batchService.allocateOutbound(any())).thenReturn(
                new com.erp.business.inventory.interfaces.batch.OutboundLotAllocation(
                        "BATCH-700", LocalDate.of(2027, 6, 30), null, null));

        service.issueInvoice(TENANT_ID, COMPANY_ID, 700L);

        assertThat(draft.getLines()).hasSize(1);
        var issuedLine = draft.getLines().get(0);
        // The issue path updates sales_invoice_lines with the allocated batch/expiry/free_qty.
        assertThat(issuedLine.getBatchNumber()).isEqualTo("BATCH-700");
        assertThat(issuedLine.getExpiryDate()).isEqualTo(LocalDate.of(2027, 6, 30));
        assertThat(issuedLine.getFreeQty()).isEqualByComparingTo("2");

        verify(batchService).allocateOutbound(any());
    }

    @Test
    @DisplayName("POS split with cash=0 and digital=0 treats entire total as unpaid credit")
    void createPosInvoice_splitZeroTender_leavesFullBalanceOpen() {
        SalesInvoice saved = createPosInvoiceWithTender("SPLIT", BigDecimal.ZERO, BigDecimal.ZERO, 54L);

        assertThat(saved.getPaidAmount()).isEqualByComparingTo("0.00");
        assertThat(saved.getBalanceAmount()).isEqualByComparingTo("100.00");
        assertThat(saved.getStatus()).isEqualTo(SalesInvoiceStatus.ISSUED);
    }
}
