package com.erp.business.sales.salesreturn;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.sales.customer.domain.Customer;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.invoice.SalesInvoiceService;
import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceLine;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.domain.SalesInvoiceType;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.sales.invoice.dto.TaxInvoiceView;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.invoice.mapper.TaxInvoiceMapper;
import com.erp.business.sales.receipt.infrastructure.persistence.CustomerReceiptRepository;
import com.erp.business.sales.salesreturn.domain.SalesReturn;
import com.erp.business.sales.salesreturn.domain.SalesReturnLine;
import com.erp.business.sales.salesreturn.infrastructure.persistence.SalesReturnRepository;
import com.erp.business.sales.salesreturn.mapper.SalesReturnMapper;
import com.erp.business.sales.shared.numbering.SalesDocumentNumberService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erpai.integration.ird.outbox.service.IrdOutboxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SalesReturnPrintViewTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;

    @Mock private SalesReturnRepository returnRepository;
    @Mock private SalesInvoiceService salesInvoiceService;
    @Mock private ItemService itemService;
    @Mock private StockMovementService stockMovementService;
    @Mock private SalesDocumentNumberService documentNumberService;
    @Mock private BusinessContextAccessor context;
    @Mock private IrdOutboxService irdOutboxService;
    @Mock private SalesInvoiceRepository invoiceRepository;
    @Mock private CustomerReceiptRepository customerReceiptRepository;
    @Mock private CompanyRepository companyRepository;
    @Mock private CustomerRepository customerRepository;

    private SalesReturnServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new SalesReturnServiceImpl(
                returnRepository,
                salesInvoiceService,
                itemService,
                stockMovementService,
                new SalesReturnMapper(),
                documentNumberService,
                context,
                irdOutboxService,
                invoiceRepository,
                customerReceiptRepository
        );
        service.setPrintViewSupport(
                new TaxInvoiceMapper(),
                companyRepository,
                customerRepository,
                null,
                null
        );
    }

    @Test
    @DisplayName("getCreditNoteView always forces SCHEDULE_5 and populates original invoice number, date (AD/BS), and reason")
    void creditNoteViewAlwaysForcesSchedule5AndIncludesOriginalBillInfo() {
        LocalDate origInvoiceDate = LocalDate.of(2026, 12, 10);
        SalesInvoice originalInvoice = SalesInvoice.draft(
                "SL000015-HO-083/84", null, null, null, null,
                1L, "CUST-1", "Pokhara Mart", null,
                origInvoiceDate, null, true, SalesInvoiceType.TAX_INVOICE,
                "NPR", 1L, 5L, null);
        originalInvoice.assignScope(TENANT_ID, COMPANY_ID);
        originalInvoice.addLine(SalesInvoiceLine.create(
                1, 10L, "SKU-1", "Rice 25kg", "BAG",
                BigDecimal.TEN, new BigDecimal("2000.00"),
                BigDecimal.ZERO, VatType.EXEMPT, BigDecimal.ZERO, null));
        originalInvoice.issue("admin");

        LocalDate returnDate = LocalDate.of(2026, 12, 20);
        SalesReturn salesReturn = SalesReturn.draft(
                "SR000001-HO-083/84", 501L, "SL000015-HO-083/84",
                null, null, 1L, "CUST-1", "Pokhara Mart", null,
                3L, returnDate, 1L, 5L, "Damaged sacks on arrival");
        salesReturn.assignScope(TENANT_ID, COMPANY_ID);
        salesReturn.addLine(SalesReturnLine.create(
                1, 10L, "SKU-1", "Rice 25kg", "BAG",
                new BigDecimal("2"), new BigDecimal("2000.00"),
                VatType.EXEMPT, BigDecimal.ZERO, "Damaged"));
        salesReturn.post("Ram Bahadur");

        Company company = Company.create(TENANT_ID, "CMP-10", "Everest Supplies");
        ReflectionTestUtils.setField(company, "panNumber", "600999111");
        Customer customer = org.mockito.Mockito.mock(Customer.class);
        when(customer.getAddress()).thenReturn("Lakeside, Pokhara");

        when(returnRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 901L))
                .thenReturn(Optional.of(salesReturn));
        when(invoiceRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 501L))
                .thenReturn(Optional.of(originalInvoice));
        when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company));
        when(customerRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 1L))
                .thenReturn(Optional.of(customer));

        TaxInvoiceView view = service.getCreditNoteView(TENANT_ID, COMPANY_ID, 901L);

        assertThat(view.documentTitle()).isEqualTo("Credit Note");
        assertThat(view.billFormat()).isEqualTo("SCHEDULE_5");
        assertThat(view.invoiceNumber()).isEqualTo("SR000001-HO-083/84");
        assertThat(view.status()).isEqualTo(SalesInvoiceStatus.ISSUED);
        assertThat(view.originalInvoiceNumber()).isEqualTo("SL000015-HO-083/84");
        assertThat(view.originalInvoiceDateAd()).isEqualTo(origInvoiceDate);
        assertThat(view.originalInvoiceDateNp()).isEqualTo(originalInvoice.getInvoiceDateNp());
        assertThat(view.documentReason()).isEqualTo("Damaged sacks on arrival");
        assertThat(view.buyerAddress()).isEqualTo("Lakeside, Pokhara");
        assertThat(view.sellerPan()).isEqualTo("600999111");
        assertThat(view.lines()).hasSize(1);
        assertThat(view.total()).isEqualByComparingTo("4000.0000");
        assertThat(view.qrPayload()).contains("SR000001-HO-083/84");
    }
}
