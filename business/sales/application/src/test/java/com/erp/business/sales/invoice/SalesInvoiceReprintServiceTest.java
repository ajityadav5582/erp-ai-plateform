package com.erp.business.sales.invoice;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.tax.TaxRateService;
import com.erp.business.sales.customer.CustomerCreditService;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceLine;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.sales.invoice.dto.SalesInvoiceReprintResponse;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.invoice.mapper.SalesInvoiceMapper;
import com.erp.business.sales.invoice.mapper.TaxInvoiceMapper;
import com.erp.business.sales.salesorder.SalesOrderService;
import com.erp.business.sales.shared.numbering.SalesDocumentNumberService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erpai.integration.ird.outbox.service.IrdOutboxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SalesInvoiceReprintServiceTest {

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
        lenient().when(context.getUserId()).thenReturn("42");
    }

    @Test
    @DisplayName("reprintInvoice records original print then increments copyNumber on subsequent reprints")
    void reprintInvoiceTracksOriginalAndCopies() {
        SalesInvoice invoice = SalesInvoice.draft(
                "SL-001", null, null, null, null,
                100L, "CUST-1", "Acme Buyer", "601234567",
                LocalDate.of(2026, 12, 23), null, true, "NPR",
                1L, null, null
        );
        invoice.assignScope(TENANT_ID, COMPANY_ID);
        invoice.addLine(SalesInvoiceLine.create(
                1, 10L, "IT-1", "Item", "PCS",
                BigDecimal.ONE, new BigDecimal("100.00"),
                BigDecimal.ZERO, VatType.TAXABLE, new BigDecimal("13.00"), null));
        invoice.issue("42");

        when(invoiceRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 55L))
                .thenReturn(Optional.of(invoice));
        when(invoiceRepository.save(any(SalesInvoice.class))).thenAnswer(inv -> inv.getArgument(0));

        SalesInvoiceReprintResponse firstPrint = service.reprintInvoice(TENANT_ID, COMPANY_ID, 55L, "A5");
        assertThat(firstPrint.isCopyOfOriginal()).isFalse();
        assertThat(firstPrint.copyNumber()).isEqualTo(0);
        assertThat(firstPrint.printCount()).isEqualTo(1);
        assertThat(firstPrint.firstPrintedAt()).isNotNull();
        assertThat(firstPrint.printPaperSize()).isEqualTo("A5");
        assertThat(invoice.getFirstPrintedAt()).isNotNull();
        assertThat(invoice.getPrintedBy()).isEqualTo("42");
        assertThat(invoice.getLastPrintedBy()).isEqualTo("42");
        assertThat(invoice.getLastPrintedAt()).isNotNull();
        assertThat(invoice.getPrintPaperSize()).isEqualTo("A5");
        var initialFirstPrintedAt = invoice.getFirstPrintedAt();

        when(context.getUserId()).thenReturn("99");
        SalesInvoiceReprintResponse secondPrint = service.reprintInvoice(TENANT_ID, COMPANY_ID, 55L, "THERMAL_80MM");
        assertThat(secondPrint.isCopyOfOriginal()).isTrue();
        assertThat(secondPrint.copyNumber()).isEqualTo(1);
        assertThat(secondPrint.printCount()).isEqualTo(2);
        assertThat(secondPrint.printPaperSize()).isEqualTo("A5");
        assertThat(invoice.getPrintPaperSize()).isEqualTo("A5");
        assertThat(invoice.getFirstPrintedAt()).isEqualTo(initialFirstPrintedAt);
        assertThat(invoice.getPrintedBy()).isEqualTo("42");
        assertThat(invoice.getLastPrintedBy()).isEqualTo("99");

        SalesInvoiceReprintResponse thirdPrint = service.reprintInvoice(TENANT_ID, COMPANY_ID, 55L, "A4");
        assertThat(thirdPrint.isCopyOfOriginal()).isTrue();
        assertThat(thirdPrint.copyNumber()).isEqualTo(2);
        assertThat(thirdPrint.printCount()).isEqualTo(3);
        assertThat(thirdPrint.printPaperSize()).isEqualTo("A5");
        assertThat(invoice.getPrintPaperSize()).isEqualTo("A5");
        assertThat(invoice.getFirstPrintedAt()).isEqualTo(initialFirstPrintedAt);
        assertThat(invoice.getPrintedBy()).isEqualTo("42");

        verify(invoiceRepository, org.mockito.Mockito.times(3)).save(invoice);
    }

    @Test
    @DisplayName("reprintInvoice blocks DRAFT invoice and leaves printCount at 0")
    void reprintInvoiceRejectsDraftInvoice() {
        SalesInvoice draft = SalesInvoice.draft(
                SalesInvoice.newDraftNumber(), null, null, null, null,
                100L, "CUST-1", "Acme Buyer", "601234567",
                LocalDate.of(2026, 12, 23), null, true, "NPR",
                1L, null, null
        );
        draft.assignScope(TENANT_ID, COMPANY_ID);

        when(invoiceRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 56L))
                .thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> service.reprintInvoice(TENANT_ID, COMPANY_ID, 56L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DRAFT");

        assertThat(draft.getPrintCount()).isEqualTo(0);
        verify(invoiceRepository, never()).save(any());
    }

    @Test
    @DisplayName("reprintInvoice blocks CANCELLED invoice and leaves printCount unchanged")
    void reprintInvoiceRejectsCancelledInvoice() {
        SalesInvoice cancelled = SalesInvoice.draft(
                "SL-002", null, null, null, null,
                100L, "CUST-1", "Acme Buyer", "601234567",
                LocalDate.of(2026, 12, 23), null, true, "NPR",
                1L, null, null
        );
        cancelled.assignScope(TENANT_ID, COMPANY_ID);
        cancelled.cancel("42", "Wrong entry");

        when(invoiceRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 57L))
                .thenReturn(Optional.of(cancelled));

        assertThatThrownBy(() -> service.reprintInvoice(TENANT_ID, COMPANY_ID, 57L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CANCELLED");

        assertThat(cancelled.getPrintCount()).isEqualTo(0);
        verify(invoiceRepository, never()).save(any());
    }
}
