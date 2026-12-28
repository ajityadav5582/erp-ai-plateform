package com.erp.business.sales.invoice;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.tax.TaxRateService;
import com.erp.business.sales.customer.CustomerCreditService;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceLine;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.domain.SalesInvoiceType;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.sales.invoice.dto.CreateDirectSalesInvoiceRequest;
import com.erp.business.sales.invoice.dto.CreateInvoiceRequest;
import com.erp.business.sales.invoice.dto.InvoiceDecisionRequest;
import com.erp.business.sales.invoice.dto.InvoiceLineRequest;
import com.erp.business.sales.invoice.dto.SalesInvoiceResponse;
import com.erp.business.sales.invoice.dto.TaxInvoiceView;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.invoice.mapper.SalesInvoiceMapper;
import com.erp.business.sales.invoice.mapper.TaxInvoiceMapper;
import com.erp.business.sales.salesorder.SalesOrderService;
import com.erp.business.sales.salesorder.domain.SalesOrderStatus;
import com.erp.business.sales.salesorder.dto.SalesOrderResponse;
import com.erp.business.sales.salesreturn.domain.ReturnStatus;
import com.erp.business.sales.salesreturn.infrastructure.persistence.SalesReturnRepository;
import com.erp.business.sales.shared.numbering.SalesDocumentNumberService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.CompanyInvoiceSettingsServiceImpl;
import com.erp.platform.identity.application.CurrentTenantProvider;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyInvoiceSettings;
import com.erp.platform.identity.infrastructure.persistence.CompanyInvoiceSettingsRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.shared.web.GlobalExceptionHandler;
import com.erpai.integration.ird.outbox.service.IrdOutboxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class SalesInvoiceIrdComplianceTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;

    @Mock private SalesInvoiceRepository invoiceRepository;
    @Mock private SalesOrderService salesOrderService;
    @Mock private ItemService itemService;
    @Mock private CustomerRepository customerRepository;
    @Mock private SalesInvoiceMapper invoiceMapper;
    @Mock private TaxInvoiceMapper taxInvoiceMapper;
    @Mock private SalesDocumentNumberService documentNumberService;
    @Mock private BusinessContextAccessor context;
    @Mock private CompanyRepository companyRepository;
    @Mock private TaxRateService taxRateService;
    @Mock private IrdOutboxService irdOutboxService;
    @Mock private StockMovementService stockMovementService;
    @Mock private CustomerCreditService customerCreditService;
    @Mock private SalesReturnRepository salesReturnRepository;

    private SalesInvoiceServiceImpl service;
    private MockMvc mockMvc;

    @BeforeEach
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
                customerCreditService,
                null,
                null,
                salesReturnRepository
        );
        lenient().when(context.getTenantId()).thenReturn(TENANT_ID);
        lenient().when(context.getCompanyId()).thenReturn(COMPANY_ID);
        lenient().when(context.getUserId()).thenReturn("user-1");

        SalesInvoiceController controller = new SalesInvoiceController(service, context);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("ABBREVIATED_TAX_INVOICE exceeding 10,000 NPR returns 400 asking for full TAX_INVOICE with buyer details")
    void abbreviatedInvoiceOver10000Returns400() throws Exception {
        ItemService.ItemResponse mockItem = mock(ItemService.ItemResponse.class);
        when(mockItem.getId()).thenReturn(101L);
        when(mockItem.getSku()).thenReturn("SKU-1");
        when(mockItem.getName()).thenReturn("TV");
        when(mockItem.getIsVatInclusive()).thenReturn(false);
        when(itemService.findById(101L)).thenReturn(Optional.of(mockItem));
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.empty());

        String body = """
                {
                  "customerName": "Walk-in",
                  "invoiceDate": "%s",
                  "invoiceType": "ABBREVIATED_TAX_INVOICE",
                  "lines": [
                    {
                      "itemId": 101,
                      "uomCode": "PCS",
                      "quantity": 1,
                      "unitPrice": 10500.00,
                      "discountPercentage": 0,
                      "vatType": "EXEMPT",
                      "vatRate": 0
                    }
                  ]
                }
                """.formatted(LocalDate.now());

        mockMvc.perform(post("/api/v1/sales/invoices/direct")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ARGUMENT"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("TAX_INVOICE")))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("buyer details")));

        verify(invoiceRepository, never()).save(any());
        verify(documentNumberService, never()).nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), anyInt());
        verify(irdOutboxService, never()).enqueueSalesBill(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("ABBREVIATED_TAX_INVOICE with excise duty line returns 400 asking for full TAX_INVOICE with buyer details")
    void abbreviatedInvoiceWithExciseDutyReturns400() throws Exception {
        ItemService.ItemResponse mockItem = mock(ItemService.ItemResponse.class);
        when(mockItem.getId()).thenReturn(102L);
        when(mockItem.getSku()).thenReturn("EXC-1");
        when(mockItem.getName()).thenReturn("Excise Beverage");
        when(mockItem.getIsVatInclusive()).thenReturn(false);
        when(mockItem.getExciseType()).thenReturn("PERCENTAGE");
        when(mockItem.getExciseRate()).thenReturn(new BigDecimal("10.00"));
        when(itemService.findById(102L)).thenReturn(Optional.of(mockItem));
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.empty());

        String body = """
                {
                  "customerName": "Walk-in",
                  "invoiceDate": "%s",
                  "invoiceType": "ABBREVIATED_TAX_INVOICE",
                  "lines": [
                    {
                      "itemId": 102,
                      "uomCode": "PCS",
                      "quantity": 1,
                      "unitPrice": 500.00,
                      "discountPercentage": 0,
                      "vatType": "EXEMPT",
                      "vatRate": 0
                    }
                  ]
                }
                """.formatted(LocalDate.now());

        mockMvc.perform(post("/api/v1/sales/invoices/direct")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ARGUMENT"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("excise duty")))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("TAX_INVOICE")));

        verify(invoiceRepository, never()).save(any());
        verify(documentNumberService, never()).nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), anyInt());
    }

    @Test
    @DisplayName("ABBREVIATED_TAX_INVOICE at exactly 10,000 NPR without excise duty issues successfully")
    void abbreviatedInvoiceAt10000Succeeds() {
        ItemService.ItemResponse mockItem = mock(ItemService.ItemResponse.class);
        when(mockItem.getId()).thenReturn(103L);
        when(mockItem.getSku()).thenReturn("SKU-3");
        when(mockItem.getName()).thenReturn("Standard Item");
        when(mockItem.getIsVatInclusive()).thenReturn(false);
        when(mockItem.getExciseType()).thenReturn("NONE");
        when(itemService.findById(103L)).thenReturn(Optional.of(mockItem));
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.empty());
        when(documentNumberService.nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), anyInt()))
                .thenReturn("SL-0003");
        when(invoiceRepository.save(any(SalesInvoice.class))).thenAnswer(inv -> {
            SalesInvoice i = inv.getArgument(0);
            if (i.getId() == null) ReflectionTestUtils.setField(i, "id", 701L);
            return i;
        });
        when(invoiceMapper.toResponse(any(SalesInvoice.class))).thenReturn(mock(SalesInvoiceResponse.class));

        InvoiceLineRequest line = new InvoiceLineRequest(
                103L, "PCS", BigDecimal.ONE, new BigDecimal("10000.00"),
                BigDecimal.ZERO, VatType.EXEMPT, BigDecimal.ZERO, "Item");
        CreateDirectSalesInvoiceRequest req = new CreateDirectSalesInvoiceRequest(
                null, "Walk-in", null, null, null, LocalDate.now(), null,
                true, "CASH", null, null, List.of(line), null, null,
                SalesInvoiceType.ABBREVIATED_TAX_INVOICE);

        SalesInvoiceResponse res = service.createDirectInvoice(TENANT_ID, COMPANY_ID, req);
        assertThat(res).isNotNull();
    }

    @Test
    @DisplayName("issueInvoice rejects draft ABBREVIATED_TAX_INVOICE > 10,000 NPR with IllegalArgumentException")
    void issueInvoiceRejectsAbbreviatedOver10000() {
        SalesInvoice draft = SalesInvoice.draft(
                "SL-004", null, null, null, null,
                null, "WALK-IN", "Walk-in", null,
                LocalDate.now(), null, false, SalesInvoiceType.ABBREVIATED_TAX_INVOICE,
                "NPR", 1L, null, null);
        draft.assignScope(TENANT_ID, COMPANY_ID);
        draft.addLine(SalesInvoiceLine.create(
                1, 10L, "IT-1", "Item", "PCS",
                BigDecimal.ONE, new BigDecimal("12000.00"),
                BigDecimal.ZERO, VatType.EXEMPT, BigDecimal.ZERO, null, null, BigDecimal.ZERO));

        when(invoiceRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 88L))
                .thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> service.issueInvoice(TENANT_ID, COMPANY_ID, 88L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ABBREVIATED_TAX_INVOICE")
                .hasMessageContaining("TAX_INVOICE")
                .hasMessageContaining("buyer details");
    }

    @Test
    @DisplayName("cancelInvoice blocks cancellation without mandatory cancel_reason")
    void cancelInvoiceRequiresReason() {
        SalesInvoice draft = sampleIssuedInvoice(LocalDate.now(ZoneId.of("Asia/Kathmandu")));
        when(invoiceRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 90L))
                .thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> service.cancelInvoice(TENANT_ID, COMPANY_ID, 90L, new InvoiceDecisionRequest("   ")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cancel_reason");
    }

    @Test
    @DisplayName("cancelInvoice blocks cancellation when active credit note exists against invoice")
    void cancelInvoiceBlocksWhenActiveCreditNoteExists() {
        SalesInvoice invoice = sampleIssuedInvoice(LocalDate.now(ZoneId.of("Asia/Kathmandu")));
        when(invoiceRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 91L))
                .thenReturn(Optional.of(invoice));
        when(salesReturnRepository.existsByTenantIdAndCompanyIdAndInvoiceIdAndStatusNot(
                TENANT_ID, COMPANY_ID, 91L, ReturnStatus.CANCELLED))
                .thenReturn(true);

        assertThatThrownBy(() -> service.cancelInvoice(TENANT_ID, COMPANY_ID, 91L, new InvoiceDecisionRequest("Wrong item")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Credit Note");

        verify(invoiceRepository, never()).save(any());
        verify(documentNumberService, never()).nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), anyInt());
    }

    @Test
    @DisplayName("cancelInvoice blocks cancellation when invoice date is on or before books_closed_up_to lock date")
    void cancelInvoiceBlocksOnOrBeforeBooksClosedUpTo() {
        LocalDate invoiceDate = LocalDate.now(ZoneId.of("Asia/Kathmandu"));
        SalesInvoice invoice = sampleIssuedInvoice(invoiceDate);
        Company company = Company.create(TENANT_ID, "CMP1", "Test Co");
        company.updateBooksClosedUpTo(invoiceDate);

        when(invoiceRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 92L))
                .thenReturn(Optional.of(invoice));
        when(salesReturnRepository.existsByTenantIdAndCompanyIdAndInvoiceIdAndStatusNot(
                TENANT_ID, COMPANY_ID, 92L, ReturnStatus.CANCELLED))
                .thenReturn(false);
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company));

        assertThatThrownBy(() -> service.cancelInvoice(TENANT_ID, COMPANY_ID, 92L, new InvoiceDecisionRequest("Duplicate")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("books lock date")
                .hasMessageContaining("credit note dated today instead");

        verify(invoiceRepository, never()).save(any());
        verify(documentNumberService, never()).nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), anyInt());
    }

    @Test
    @DisplayName("cancelInvoice blocks cancellation when invoice date is on or before books_lock_date")
    void cancelInvoiceBlocksOnOrBeforeBooksLockDate() {
        LocalDate invoiceDate = LocalDate.now(ZoneId.of("Asia/Kathmandu"));
        SalesInvoice invoice = sampleIssuedInvoice(invoiceDate);
        Company company = Company.create(TENANT_ID, "CMP1", "Test Co");
        company.updateBooksLockDate(invoiceDate);

        assertThat(company.getBooksClosedUpTo()).isEqualTo(invoiceDate);

        when(invoiceRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 920L))
                .thenReturn(Optional.of(invoice));
        when(salesReturnRepository.existsByTenantIdAndCompanyIdAndInvoiceIdAndStatusNot(
                TENANT_ID, COMPANY_ID, 920L, ReturnStatus.CANCELLED))
                .thenReturn(false);
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company));

        assertThatThrownBy(() -> service.cancelInvoice(TENANT_ID, COMPANY_ID, 920L, new InvoiceDecisionRequest("Duplicate")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("books lock date")
                .hasMessageContaining("credit note dated today instead");

        verify(invoiceRepository, never()).save(any());
    }

    @Test
    @DisplayName("cancelInvoice succeeds when reason given, no active credit note, and invoiceDate is after books_closed_up_to")
    void cancelInvoiceSucceedsWhenChecksPass() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kathmandu"));
        SalesInvoice invoice = sampleIssuedInvoice(today);
        Company company = Company.create(TENANT_ID, "CMP1", "Test Co");
        company.updateBooksClosedUpTo(today.minusDays(1));

        when(invoiceRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 93L))
                .thenReturn(Optional.of(invoice));
        when(salesReturnRepository.existsByTenantIdAndCompanyIdAndInvoiceIdAndStatusNot(
                TENANT_ID, COMPANY_ID, 93L, ReturnStatus.CANCELLED))
                .thenReturn(false);
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company));
        when(invoiceRepository.save(any(SalesInvoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceMapper.toResponse(any(SalesInvoice.class))).thenReturn(mock(SalesInvoiceResponse.class));

        service.cancelInvoice(TENANT_ID, COMPANY_ID, 93L, new InvoiceDecisionRequest("Customer cancelled"));

        assertThat(invoice.getStatus()).isEqualTo(SalesInvoiceStatus.CANCELLED);
        assertThat(invoice.getCancellationReason()).isEqualTo("Customer cancelled");
        assertThat(invoice.getBalanceAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("createInvoice keeps draft placeholder without allocating sequential number until issueInvoice")
    void createInvoiceDefersSequentialNumberUntilIssue() {
        SalesOrderResponse order = mock(SalesOrderResponse.class);
        when(order.id()).thenReturn(200L);
        when(order.soNumber()).thenReturn("SO-200");
        when(order.status()).thenReturn(SalesOrderStatus.CONFIRMED);
        when(order.customerId()).thenReturn(1L);
        when(order.customerCode()).thenReturn("C-1");
        when(order.customerName()).thenReturn("Buyer");
        when(order.customerPanNumber()).thenReturn("601234567");
        when(order.currency()).thenReturn("NPR");
        when(order.fiscalYearId()).thenReturn(1L);
        when(order.branchId()).thenReturn(1L);
        when(salesOrderService.getOrderById(TENANT_ID, COMPANY_ID, 200L)).thenReturn(order);

        ItemService.ItemResponse mockItem = mock(ItemService.ItemResponse.class);
        when(mockItem.getId()).thenReturn(10L);
        when(mockItem.getSku()).thenReturn("IT-1");
        when(mockItem.getName()).thenReturn("Item");
        when(mockItem.getIsVatInclusive()).thenReturn(false);
        when(itemService.findById(10L)).thenReturn(Optional.of(mockItem));
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.empty());
        when(invoiceRepository.save(any(SalesInvoice.class))).thenAnswer(inv -> {
            SalesInvoice i = inv.getArgument(0);
            if (i.getId() == null) ReflectionTestUtils.setField(i, "id", 801L);
            return i;
        });

        SalesInvoiceMapper realMapper = new SalesInvoiceMapper();
        when(invoiceMapper.toResponse(any(SalesInvoice.class)))
                .thenAnswer(inv -> realMapper.toResponse(inv.getArgument(0)));

        InvoiceLineRequest line = new InvoiceLineRequest(
                10L, "PCS", BigDecimal.ONE, new BigDecimal("1000.00"),
                BigDecimal.ZERO, VatType.EXEMPT, BigDecimal.ZERO, "Item");
        SalesInvoiceResponse draftRes = service.createInvoice(
                TENANT_ID, COMPANY_ID,
                new CreateInvoiceRequest(200L, null, LocalDate.now(), null, null, List.of(line)));

        assertThat(draftRes.status()).isEqualTo(SalesInvoiceStatus.DRAFT);
        assertThat(draftRes.invoiceNumber()).startsWith("DRAFT-");
        verify(documentNumberService, never()).nextFormattedNumber(
                any(), any(), any(), any(), any(), any(), any(), any(), anyInt());

        SalesInvoice persistedDraft = SalesInvoice.draft(
                draftRes.invoiceNumber(), 200L, "SO-200", null, null,
                1L, "C-1", "Buyer", "601234567", LocalDate.now(), null,
                true, SalesInvoiceType.TAX_INVOICE, "NPR", 1L, 1L, null);
        persistedDraft.assignScope(TENANT_ID, COMPANY_ID);
        persistedDraft.addLine(SalesInvoiceLine.create(
                1, 10L, "IT-1", "Item", "PCS",
                BigDecimal.ONE, new BigDecimal("1000.00"),
                BigDecimal.ZERO, VatType.EXEMPT, BigDecimal.ZERO, null));

        TaxInvoiceView draftView = new TaxInvoiceMapper().toView(
                persistedDraft, "Seller Co", "600000001", "Kathmandu", "Lalitpur", "082/83", null);
        assertThat(draftView.invoiceNumber()).isEqualTo("Draft");
        assertThat(draftView.qrPayload()).isEmpty();

        when(invoiceRepository.findByTenantIdAndCompanyIdAndIdForUpdate(TENANT_ID, COMPANY_ID, 801L))
                .thenReturn(Optional.of(persistedDraft));
        when(documentNumberService.nextFormattedNumber(
                any(), any(), any(), any(), any(), any(), any(), any(), anyInt()))
                .thenReturn("SL000001-HO-082/83");
        when(context.getCurrentUserFullName()).thenReturn("Sita Adhikari");

        SalesInvoiceResponse issuedRes = service.issueInvoice(TENANT_ID, COMPANY_ID, 801L);
        assertThat(issuedRes.status()).isEqualTo(SalesInvoiceStatus.ISSUED);
        assertThat(issuedRes.invoiceNumber()).isEqualTo("SL000001-HO-082/83");
        assertThat(issuedRes.issuedBy()).isEqualTo("Sita Adhikari");
        assertThat(issuedRes.issuedAt()).isNotNull();
        verify(invoiceRepository).findByTenantIdAndCompanyIdAndIdForUpdate(TENANT_ID, COMPANY_ID, 801L);
    }

    @Test
    @DisplayName("issueInvoice blocks issuing an older draft after sequence lock if a newer invoice was issued")
    void issueInvoiceRejectsOutOfOrderDraftChronologically() {
        LocalDate draftDate = LocalDate.now(ZoneId.of("Asia/Kathmandu")).minusDays(3);
        LocalDate newerIssuedDate = LocalDate.now(ZoneId.of("Asia/Kathmandu")).minusDays(1);

        SalesInvoice olderDraft = SalesInvoice.draft(
                SalesInvoice.newDraftNumber(), 201L, "SO-201", null, null,
                1L, "C-1", "Buyer", "601234567", draftDate, null,
                true, SalesInvoiceType.TAX_INVOICE, "NPR", 1L, 1L, null);
        olderDraft.assignScope(TENANT_ID, COMPANY_ID);
        olderDraft.addLine(SalesInvoiceLine.create(
                1, 10L, "IT-1", "Item", "PCS",
                BigDecimal.ONE, new BigDecimal("1000.00"),
                BigDecimal.ZERO, VatType.EXEMPT, BigDecimal.ZERO, null));

        when(invoiceRepository.findByTenantIdAndCompanyIdAndIdForUpdate(TENANT_ID, COMPANY_ID, 802L))
                .thenReturn(Optional.of(olderDraft));
        when(documentNumberService.nextFormattedNumber(
                any(), any(), any(), any(), any(), any(), any(), any(), anyInt()))
                .thenReturn("SL000002-HO-082/83");
        when(invoiceRepository.findMaxIssuedInvoiceDate(COMPANY_ID, 1L, 1L))
                .thenReturn(Optional.of(newerIssuedDate));

        assertThatThrownBy(() -> service.issueInvoice(TENANT_ID, COMPANY_ID, 802L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Chronological order violation")
                .hasMessageContaining(newerIssuedDate.toString());

        verify(invoiceRepository, never()).save(any());
    }

    @Test
    @DisplayName("transactionDate defaults to invoiceDate when omitted and preserves an earlier distinct date when provided")
    void transactionDateDefaultsAndDistinctEarlierDateSupported() {
        LocalDate invoiceDate = LocalDate.of(2026, 12, 20);
        LocalDate earlierTxDate = LocalDate.of(2026, 12, 15);

        SalesInvoice defaulted = SalesInvoice.draft(
                SalesInvoice.newDraftNumber(), null, null, null, null,
                1L, "C-1", "Buyer", "601234567", invoiceDate, null, null,
                true, SalesInvoiceType.TAX_INVOICE, "NPR", 1L, 1L, null);
        defaulted.assignScope(TENANT_ID, COMPANY_ID);
        defaulted.addLine(SalesInvoiceLine.create(
                1, 10L, "IT-1", "Item", "PCS",
                BigDecimal.ONE, new BigDecimal("500.00"),
                BigDecimal.ZERO, VatType.EXEMPT, BigDecimal.ZERO, null));

        TaxInvoiceView defaultView = new TaxInvoiceMapper().toView(
                defaulted, "Seller", "600000001", "Kathmandu", "Lalitpur", "083/84", null);
        assertThat(defaulted.getTransactionDate()).isEqualTo(invoiceDate);
        assertThat(defaulted.getTransactionDateNp()).isEqualTo(defaulted.getInvoiceDateNp());
        assertThat(defaultView.transactionDate()).isEqualTo(invoiceDate);
        assertThat(defaultView.transactionDateNp()).isEqualTo(defaulted.getInvoiceDateNp());

        SalesInvoice distinct = SalesInvoice.draft(
                SalesInvoice.newDraftNumber(), null, null, null, null,
                1L, "C-1", "Buyer", "601234567", invoiceDate, earlierTxDate, null,
                true, SalesInvoiceType.TAX_INVOICE, "NPR", 1L, 1L, null);
        distinct.assignScope(TENANT_ID, COMPANY_ID);
        distinct.addLine(SalesInvoiceLine.create(
                1, 10L, "IT-1", "Item", "PCS",
                BigDecimal.ONE, new BigDecimal("500.00"),
                BigDecimal.ZERO, VatType.EXEMPT, BigDecimal.ZERO, null));

        TaxInvoiceView distinctView = new TaxInvoiceMapper().toView(
                distinct, "Seller", "600000001", "Kathmandu", "Lalitpur", "083/84", null);
        assertThat(distinct.getInvoiceDate()).isEqualTo(invoiceDate);
        assertThat(distinct.getTransactionDate()).isEqualTo(earlierTxDate);
        assertThat(distinct.getTransactionDateNp()).isNotEqualTo(distinct.getInvoiceDateNp());
        assertThat(distinctView.transactionDate()).isEqualTo(earlierTxDate);
        assertThat(distinctView.transactionDateNp()).isEqualTo(distinct.getTransactionDateNp());
    }

    @Test
    @DisplayName("getTaxInvoiceView resolves SCHEDULE_5KHA for non-PAN buyers and forces SCHEDULE_5 when buyer PAN is present")
    void getTaxInvoiceViewResolvesSchedule5KhaAndForcesSchedule5ForBuyerPan() {
        CompanyInvoiceSettingsRepository settingsRepo = org.mockito.Mockito.mock(CompanyInvoiceSettingsRepository.class);
        CompanyInvoiceSettingsServiceImpl settingsService = new CompanyInvoiceSettingsServiceImpl(
                settingsRepo, companyRepository, org.mockito.Mockito.mock(CurrentTenantProvider.class));

        CompanyInvoiceSettings settings = CompanyInvoiceSettings.create(TENANT_ID, COMPANY_ID);
        settings.setDefaultFormat(CompanyInvoiceSettings.InvoiceFormat.SCHEDULE_5KHA);
        when(settingsRepo.findByTenantIdAndCompanyId(TENANT_ID, COMPANY_ID)).thenReturn(Optional.of(settings));

        SalesInvoiceServiceImpl realMapperService = new SalesInvoiceServiceImpl(
                invoiceRepository, salesOrderService, itemService, customerRepository,
                new SalesInvoiceMapper(), new TaxInvoiceMapper(), documentNumberService, context,
                companyRepository, taxRateService, irdOutboxService, stockMovementService,
                customerCreditService);
        realMapperService.setCompanyInvoiceSettingsSupport(settingsService, settingsRepo);

        Company company = Company.create(TENANT_ID, "CMP-10", "Himalayan Store");
        ReflectionTestUtils.setField(company, "panNumber", "600000001");
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company));

        // 1. Unregistered buyer (no PAN) -> gets company default SCHEDULE_5KHA
        SalesInvoice b2cInvoice = SalesInvoice.draft(
                "SL000010-HO-083/84", null, null, null, null,
                1L, "C-B2C", "Walk-in Customer", null,
                LocalDate.of(2026, 12, 20), null, true, SalesInvoiceType.TAX_INVOICE,
                "NPR", 1L, null, null);
        b2cInvoice.assignScope(TENANT_ID, COMPANY_ID);
        b2cInvoice.addLine(SalesInvoiceLine.create(
                1, 10L, "IT-1", "Item", "PCS",
                BigDecimal.ONE, new BigDecimal("1000.00"),
                BigDecimal.ZERO, VatType.TAXABLE, new BigDecimal("13.00"), null));
        b2cInvoice.issue("cashier");

        when(invoiceRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 910L))
                .thenReturn(Optional.of(b2cInvoice));

        TaxInvoiceView b2cView = realMapperService.getTaxInvoiceView(TENANT_ID, COMPANY_ID, 910L);
        assertThat(b2cView.billFormat()).isEqualTo("SCHEDULE_5KHA");

        // 2. Registered B2B buyer (9-digit PAN) -> forced to SCHEDULE_5
        SalesInvoice b2bInvoice = SalesInvoice.draft(
                "SL000011-HO-083/84", null, null, null, null,
                2L, "C-B2B", "B2B Buyer Pvt Ltd", "601234567",
                LocalDate.of(2026, 12, 20), null, true, SalesInvoiceType.TAX_INVOICE,
                "NPR", 1L, null, null);
        b2bInvoice.assignScope(TENANT_ID, COMPANY_ID);
        b2bInvoice.addLine(SalesInvoiceLine.create(
                1, 10L, "IT-1", "Item", "PCS",
                BigDecimal.ONE, new BigDecimal("1000.00"),
                BigDecimal.ZERO, VatType.TAXABLE, new BigDecimal("13.00"), null));
        b2bInvoice.issue("cashier");

        when(invoiceRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 911L))
                .thenReturn(Optional.of(b2bInvoice));

        TaxInvoiceView b2bView = realMapperService.getTaxInvoiceView(TENANT_ID, COMPANY_ID, 911L);
        assertThat(b2bView.billFormat()).isEqualTo("SCHEDULE_5");
    }

    @Test
    @DisplayName("getTaxInvoiceView includes stamp/signature only on issued invoices and omits them on DRAFT/CANCELLED")
    void getTaxInvoiceViewExposesStampSignatureOnlyWhenIssued() {
        CompanyInvoiceSettingsRepository settingsRepo = org.mockito.Mockito.mock(CompanyInvoiceSettingsRepository.class);
        CompanyInvoiceSettingsServiceImpl settingsService = new CompanyInvoiceSettingsServiceImpl(
                settingsRepo, companyRepository, org.mockito.Mockito.mock(CurrentTenantProvider.class));

        CompanyInvoiceSettings settings = CompanyInvoiceSettings.create(TENANT_ID, COMPANY_ID);
        settings.setStampImageUrl("data:image/png;base64,STAMP");
        settings.setSignatureImageUrl("data:image/png;base64,SIG");
        settings.setStampSignatureSize(CompanyInvoiceSettings.StampSignatureSize.LARGE);
        settings.setStampOnInvoices(true);
        settings.setStampOnReceipts(false);
        settings.setStampOnNotes(true);
        when(settingsRepo.findByTenantIdAndCompanyId(TENANT_ID, COMPANY_ID)).thenReturn(Optional.of(settings));

        SalesInvoiceServiceImpl realMapperService = new SalesInvoiceServiceImpl(
                invoiceRepository, salesOrderService, itemService, customerRepository,
                new SalesInvoiceMapper(), new TaxInvoiceMapper(), documentNumberService, context,
                companyRepository, taxRateService, irdOutboxService, stockMovementService,
                customerCreditService);
        realMapperService.setCompanyInvoiceSettingsSupport(settingsService, settingsRepo);

        Company company = Company.create(TENANT_ID, "CMP-10", "Himalayan Store");
        ReflectionTestUtils.setField(company, "panNumber", "600000001");
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company));

        // 1. ISSUED invoice -> carries stamp/signature metadata
        SalesInvoice issued = sampleIssuedInvoice(LocalDate.of(2026, 12, 20));
        when(invoiceRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 920L))
                .thenReturn(Optional.of(issued));
        TaxInvoiceView issuedView = realMapperService.getTaxInvoiceView(TENANT_ID, COMPANY_ID, 920L);
        assertThat(issuedView.stampImageUrl()).isEqualTo("data:image/png;base64,STAMP");
        assertThat(issuedView.signatureImageUrl()).isEqualTo("data:image/png;base64,SIG");
        assertThat(issuedView.stampSignatureSize()).isEqualTo("LARGE");
        assertThat(issuedView.stampOnInvoices()).isTrue();
        assertThat(issuedView.stampOnNotes()).isTrue();

        // 2. DRAFT invoice -> strips stamp/signature metadata completely
        SalesInvoice draft = SalesInvoice.draft(
                SalesInvoice.newDraftNumber(), null, null, null, null,
                1L, "C-1", "Buyer", "601234567", LocalDate.of(2026, 12, 20), null,
                true, SalesInvoiceType.TAX_INVOICE, "NPR", 1L, 1L, null);
        draft.assignScope(TENANT_ID, COMPANY_ID);
        when(invoiceRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 921L))
                .thenReturn(Optional.of(draft));
        TaxInvoiceView draftView = realMapperService.getTaxInvoiceView(TENANT_ID, COMPANY_ID, 921L);
        assertThat(draftView.stampImageUrl()).isNull();
        assertThat(draftView.signatureImageUrl()).isNull();
        assertThat(draftView.stampOnInvoices()).isFalse();
    }

    private SalesInvoice sampleIssuedInvoice(LocalDate invoiceDate) {
        SalesInvoice invoice = SalesInvoice.draft(
                "SL-900", null, null, null, null,
                1L, "C-1", "Buyer", "601234567",
                invoiceDate, null, true, SalesInvoiceType.TAX_INVOICE,
                "NPR", 1L, null, null);
        invoice.assignScope(TENANT_ID, COMPANY_ID);
        invoice.addLine(SalesInvoiceLine.create(
                1, 10L, "IT-1", "Item", "PCS",
                BigDecimal.ONE, new BigDecimal("1000.00"),
                BigDecimal.ZERO, VatType.TAXABLE, new BigDecimal("13.00"), null));
        invoice.issue("user-1");
        return invoice;
    }
}
