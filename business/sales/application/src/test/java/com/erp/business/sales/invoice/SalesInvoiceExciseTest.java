package com.erp.business.sales.invoice;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.tax.TaxRateService;
import com.erp.business.sales.customer.CustomerCreditService;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceType;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.sales.invoice.dto.CreateDirectSalesInvoiceRequest;
import com.erp.business.sales.invoice.dto.InvoiceLineRequest;
import com.erp.business.sales.invoice.dto.SalesInvoiceResponse;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.invoice.mapper.SalesInvoiceMapper;
import com.erp.business.sales.invoice.mapper.TaxInvoiceMapper;
import com.erp.business.sales.salesorder.SalesOrderService;
import com.erp.business.sales.shared.numbering.SalesDocumentNumberService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.shared.event.SalesInvoiceIssuedEvent;
import com.erpai.integration.ird.outbox.service.IrdOutboxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SalesInvoiceExciseTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;

    private SalesInvoiceRepository invoiceRepository;
    private ItemService itemService;
    private CompanyRepository companyRepository;
    private SalesDocumentNumberService documentNumberService;
    private ApplicationEventPublisher eventPublisher;
    private SalesInvoiceServiceImpl service;

    @BeforeEach
    void setUp() {
        invoiceRepository = mock(SalesInvoiceRepository.class);
        SalesOrderService salesOrderService = mock(SalesOrderService.class);
        itemService = mock(ItemService.class);
        CustomerRepository customerRepository = mock(CustomerRepository.class);
        SalesInvoiceMapper invoiceMapper = new SalesInvoiceMapper();
        TaxInvoiceMapper taxInvoiceMapper = new TaxInvoiceMapper();
        documentNumberService = mock(SalesDocumentNumberService.class);
        BusinessContextAccessor context = mock(BusinessContextAccessor.class);
        companyRepository = mock(CompanyRepository.class);
        TaxRateService taxRateService = mock(TaxRateService.class);
        IrdOutboxService irdOutboxService = mock(IrdOutboxService.class);
        StockMovementService stockMovementService = mock(StockMovementService.class);
        CustomerCreditService customerCreditService = mock(CustomerCreditService.class);
        eventPublisher = mock(ApplicationEventPublisher.class);

        when(context.getTenantId()).thenReturn(TENANT_ID);
        when(context.getCompanyId()).thenReturn(COMPANY_ID);
        when(context.getUserId()).thenReturn("7");
        when(context.getCurrentUserFullName()).thenReturn("Excise Admin");
        when(context.findFiscalYearId()).thenReturn(1L);

        when(documentNumberService.nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), anyInt()))
                .thenReturn("SL-2083-0001");
        when(invoiceRepository.save(any(SalesInvoice.class))).thenAnswer(inv -> {
            SalesInvoice i = inv.getArgument(0);
            if (i.getId() == null) {
                ReflectionTestUtils.setField(i, "id", 501L);
            }
            return i;
        });

        service = new SalesInvoiceServiceImpl(
                invoiceRepository, salesOrderService, itemService, customerRepository,
                invoiceMapper, taxInvoiceMapper, documentNumberService, context,
                companyRepository, taxRateService, irdOutboxService, stockMovementService,
                customerCreditService, eventPublisher);
    }

    @Test
    @DisplayName("Schedule 13: 100 @ 100 = 10,000; 10% excise before 5% discount = 1,000; net taxable = 10,500; VAT = 1,365; grand total = 11,865")
    void schedule13ExciseCalculatedBeforeDiscountAndAddedToVatBase() {
        Company company = mock(Company.class);
        when(company.isVatEffectiveAsOf(any())).thenReturn(true);
        when(company.isExciseSelfReleaseEnabled()).thenReturn(true);
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company));

        ItemService.ItemResponse item = mock(ItemService.ItemResponse.class);
        when(item.getId()).thenReturn(100L);
        when(item.getSku()).thenReturn("BEV-01");
        when(item.getName()).thenReturn("Malt Beverage");
        when(item.getIsVatInclusive()).thenReturn(false);
        when(item.getExciseType()).thenReturn("PERCENTAGE");
        when(item.getExciseRate()).thenReturn(new BigDecimal("10.00"));
        when(itemService.findById(100L)).thenReturn(Optional.of(item));

        InvoiceLineRequest line = new InvoiceLineRequest(
                100L, "BTL", new BigDecimal("100"), new BigDecimal("100.00"),
                new BigDecimal("5.00"), VatType.TAXABLE, new BigDecimal("13.00"), "Excise goods");

        CreateDirectSalesInvoiceRequest req = new CreateDirectSalesInvoiceRequest(
                null, "Retailer A", "123456789", 1L, null,
                LocalDate.now(), LocalDate.now(), false, "CREDIT", null, null,
                List.of(line), null, false, SalesInvoiceType.TAX_INVOICE);

        SalesInvoiceResponse response = service.createDirectInvoice(TENANT_ID, COMPANY_ID, req);

        assertThat(response.subtotalAmount()).isEqualByComparingTo("9500.0000");
        assertThat(response.exciseAmount()).isEqualByComparingTo("1000.0000");
        assertThat(response.taxableAmount()).isEqualByComparingTo("10500.0000");
        assertThat(response.vatAmount()).isEqualByComparingTo("1365.0000");
        assertThat(response.totalAmount()).isEqualByComparingTo("11865.0000");
        assertThat(response.lines().get(0).exciseAmount()).isEqualByComparingTo("1000.0000");

        ArgumentCaptor<SalesInvoiceIssuedEvent> eventCaptor = ArgumentCaptor.forClass(SalesInvoiceIssuedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().exciseAmount()).isEqualByComparingTo("1000.0000");
        assertThat(eventCaptor.getValue().vatAmount()).isEqualByComparingTo("1365.0000");
        assertThat(eventCaptor.getValue().totalAmount()).isEqualByComparingTo("11865.0000");
    }

    @Test
    @DisplayName("Export sales charge 0 excise and 0 VAT even when company & item carry excise")
    void exportSalesChargeZeroExciseAndZeroVat() {
        Company company = mock(Company.class);
        when(company.isVatEffectiveAsOf(any())).thenReturn(true);
        when(company.isExciseSelfReleaseEnabled()).thenReturn(true);
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company));

        ItemService.ItemResponse item = mock(ItemService.ItemResponse.class);
        when(item.getId()).thenReturn(101L);
        when(item.getSku()).thenReturn("BEV-EXP");
        when(item.getName()).thenReturn("Export Beverage");
        when(item.getIsVatInclusive()).thenReturn(false);
        when(item.getExciseType()).thenReturn("PERCENTAGE");
        when(item.getExciseRate()).thenReturn(new BigDecimal("10.00"));
        when(itemService.findById(101L)).thenReturn(Optional.of(item));

        InvoiceLineRequest line = new InvoiceLineRequest(
                101L, "BTL", new BigDecimal("100"), new BigDecimal("100.00"),
                new BigDecimal("5.00"), VatType.EXPORT, new BigDecimal("13.00"), "Export shipment");

        CreateDirectSalesInvoiceRequest req = new CreateDirectSalesInvoiceRequest(
                null, "Foreign Buyer Ltd", null, 1L, null,
                LocalDate.now(), LocalDate.now(), false, "CREDIT", null, null,
                List.of(line), null, false, SalesInvoiceType.TAX_INVOICE);

        SalesInvoiceResponse response = service.createDirectInvoice(TENANT_ID, COMPANY_ID, req);

        assertThat(response.subtotalAmount()).isEqualByComparingTo("9500.0000");
        assertThat(response.exciseAmount()).isEqualByComparingTo("0.0000");
        assertThat(response.zeroRatedAmount()).isEqualByComparingTo("9500.0000");
        assertThat(response.vatAmount()).isEqualByComparingTo("0.0000");
        assertThat(response.totalAmount()).isEqualByComparingTo("9500.0000");
    }

    @Test
    @DisplayName("Company with exciseEnabled = false leaves non-excise invoices unchanged")
    void companyWithExciseDisabledLeavesInvoicesUnchanged() {
        Company company = mock(Company.class);
        when(company.isVatEffectiveAsOf(any())).thenReturn(true);
        when(company.isExciseSelfReleaseEnabled()).thenReturn(false);
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company));

        ItemService.ItemResponse item = mock(ItemService.ItemResponse.class);
        when(item.getId()).thenReturn(102L);
        when(item.getSku()).thenReturn("STD-01");
        when(item.getName()).thenReturn("Standard Goods");
        when(item.getIsVatInclusive()).thenReturn(false);
        when(item.getExciseType()).thenReturn("NONE");
        when(itemService.findById(102L)).thenReturn(Optional.of(item));

        InvoiceLineRequest line = new InvoiceLineRequest(
                102L, "PCS", new BigDecimal("100"), new BigDecimal("100.00"),
                new BigDecimal("5.00"), VatType.TAXABLE, new BigDecimal("13.00"), "Standard sale");

        CreateDirectSalesInvoiceRequest req = new CreateDirectSalesInvoiceRequest(
                null, "Local Buyer", "987654321", 1L, null,
                LocalDate.now(), LocalDate.now(), false, "CREDIT", null, null,
                List.of(line), null, false, SalesInvoiceType.TAX_INVOICE);

        SalesInvoiceResponse response = service.createDirectInvoice(TENANT_ID, COMPANY_ID, req);

        assertThat(response.subtotalAmount()).isEqualByComparingTo("9500.0000");
        assertThat(response.exciseAmount()).isEqualByComparingTo("0.0000");
        assertThat(response.taxableAmount()).isEqualByComparingTo("9500.0000");
        assertThat(response.vatAmount()).isEqualByComparingTo("1235.0000");
        assertThat(response.totalAmount()).isEqualByComparingTo("10735.0000");
    }
}
