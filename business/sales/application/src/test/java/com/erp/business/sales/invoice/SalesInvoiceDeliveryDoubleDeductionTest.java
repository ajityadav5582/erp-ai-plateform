package com.erp.business.sales.invoice;

import com.erp.business.inventory.interfaces.batch.BatchSerialTrackingService;
import com.erp.business.inventory.interfaces.batch.OutboundLotAllocation;
import com.erp.business.inventory.interfaces.batch.OutboundLotRequest;
import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.tax.TaxRateService;
import com.erp.business.sales.customer.CustomerCreditService;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.delivery.domain.DeliveryStatus;
import com.erp.business.sales.delivery.domain.SalesDelivery;
import com.erp.business.sales.delivery.domain.SalesDeliveryLine;
import com.erp.business.sales.delivery.infrastructure.persistence.SalesDeliveryRepository;
import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceLine;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.domain.SalesInvoiceType;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.sales.invoice.dto.SalesInvoiceResponse;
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
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Guards against the double-deduction of FEFO batch stock: a Sales Invoice created from a
 * posted Sales Delivery must not run FEFO allocation again on {@code issueInvoice()}.
 */
@ExtendWith(MockitoExtension.class)
class SalesInvoiceDeliveryDoubleDeductionTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;
    private static final Long INVOICE_ID = 500L;
    private static final Long DELIVERY_ID = 88L;
    private static final Long SALES_ORDER_ID = 70L;
    private static final Long ITEM_ID = 18L;
    private static final String BATCH = "B-001";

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
    @Mock private SalesDeliveryRepository salesDeliveryRepository;
    @Mock private BatchSerialTrackingService batchSerialTrackingService;

    private SalesInvoiceServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new SalesInvoiceServiceImpl(
                invoiceRepository, salesOrderService, itemService, customerRepository,
                invoiceMapper, taxInvoiceMapper, documentNumberService, context,
                companyRepository, taxRateService, irdOutboxService, stockMovementService,
                customerCreditService);
        service.setBatchSerialTrackingService(batchSerialTrackingService);
        service.setSalesDeliveryRepository(salesDeliveryRepository);
        lenient().when(context.getTenantId()).thenReturn(TENANT_ID);
        lenient().when(context.getCompanyId()).thenReturn(COMPANY_ID);
        lenient().when(context.getUserId()).thenReturn("user-1");
    }

    @Test
    @DisplayName("issueInvoice for an invoice from a POSTED delivery does not deduct FEFO batch a second time")
    void issueInvoiceSkipsBatchDeductionWhenDeliveryAlreadyPosted() {
        SalesInvoice invoice = draftInvoiceLinkedToDelivery();
        SalesDelivery postedDelivery = postedDeliveryWithBatch();

        when(invoiceRepository.findByTenantIdAndCompanyIdAndIdForUpdate(TENANT_ID, COMPANY_ID, INVOICE_ID))
                .thenReturn(Optional.of(invoice));
        when(salesDeliveryRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, DELIVERY_ID))
                .thenReturn(Optional.of(postedDelivery));
        when(documentNumberService.nextFormattedNumber(
                any(), any(), any(), any(), any(), any(), any(), any(), anyInt()))
                .thenReturn("SI-0001");
        when(invoiceRepository.save(any(SalesInvoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceMapper.toResponse(any(SalesInvoice.class))).thenReturn(mock(SalesInvoiceResponse.class));

        service.issueInvoice(TENANT_ID, COMPANY_ID, INVOICE_ID);

        // The delivery already consumed the batch; issueInvoice must not allocate again.
        verify(batchSerialTrackingService, never()).allocateOutbound(any(OutboundLotRequest.class));
        assertThat(invoice.getStatus()).isEqualTo(SalesInvoiceStatus.ISSUED);

        // Batch number/expiry from the delivery line are preserved on the invoice line.
        SalesInvoiceLine line = invoice.getLines().get(0);
        assertThat(line.getBatchNumber()).isEqualTo(BATCH);
        assertThat(line.getExpiryDate()).isEqualTo(LocalDate.of(2027, 12, 31));
    }

    @Test
    @DisplayName("issueInvoice for a direct/cash invoice (no posted delivery) still deducts FEFO batch")
    void issueInvoiceStillDeductsBatchWhenNoPostedDelivery() {
        SalesInvoice invoice = draftInvoiceWithoutDelivery();

        when(invoiceRepository.findByTenantIdAndCompanyIdAndIdForUpdate(TENANT_ID, COMPANY_ID, INVOICE_ID))
                .thenReturn(Optional.of(invoice));
        when(documentNumberService.nextFormattedNumber(
                any(), any(), any(), any(), any(), any(), any(), any(), anyInt()))
                .thenReturn("SI-0002");
        when(batchSerialTrackingService.allocateOutbound(any(OutboundLotRequest.class)))
                .thenReturn(new OutboundLotAllocation(BATCH, LocalDate.of(2027, 12, 31), null, null));
        when(invoiceRepository.save(any(SalesInvoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceMapper.toResponse(any(SalesInvoice.class))).thenReturn(mock(SalesInvoiceResponse.class));

        service.issueInvoice(TENANT_ID, COMPANY_ID, INVOICE_ID);

        verify(batchSerialTrackingService).allocateOutbound(any(OutboundLotRequest.class));
        SalesInvoiceLine line = invoice.getLines().get(0);
        assertThat(line.getBatchNumber()).isEqualTo(BATCH);
        assertThat(line.getExpiryDate()).isEqualTo(LocalDate.of(2027, 12, 31));
    }

    @Test
    @DisplayName("issueInvoice skips batch deduction when the invoice has no deliveryId but its sales order has a POSTED delivery")
    void issueInvoiceSkipsBatchDeductionWhenOrderHasPostedDelivery() {
        SalesInvoice invoice = draftInvoiceWithoutDelivery();
        SalesDelivery postedDelivery = postedDeliveryWithBatch();

        when(invoiceRepository.findByTenantIdAndCompanyIdAndIdForUpdate(TENANT_ID, COMPANY_ID, INVOICE_ID))
                .thenReturn(Optional.of(invoice));
        when(salesDeliveryRepository.findByTenantIdAndCompanyIdAndSalesOrderIdAndStatus(
                TENANT_ID, COMPANY_ID, SALES_ORDER_ID, DeliveryStatus.POSTED))
                .thenReturn(List.of(postedDelivery));
        when(documentNumberService.nextFormattedNumber(
                any(), any(), any(), any(), any(), any(), any(), any(), anyInt()))
                .thenReturn("SI-0003");
        when(invoiceRepository.save(any(SalesInvoice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceMapper.toResponse(any(SalesInvoice.class))).thenReturn(mock(SalesInvoiceResponse.class));

        service.issueInvoice(TENANT_ID, COMPANY_ID, INVOICE_ID);

        verify(batchSerialTrackingService, never()).allocateOutbound(any(OutboundLotRequest.class));
        assertThat(invoice.getLines().get(0).getBatchNumber()).isEqualTo(BATCH);
    }

    private SalesInvoice draftInvoiceLinkedToDelivery() {
        SalesInvoice invoice = SalesInvoice.draft(
                SalesInvoice.newDraftNumber(), SALES_ORDER_ID, "SO-000001", DELIVERY_ID, "DEL-000001",
                55L, "C-55", "Buyer", "601234567", LocalDate.now(), LocalDate.now(),
                true, SalesInvoiceType.TAX_INVOICE, "NPR", 1L, 1L, null);
        invoice.assignScope(TENANT_ID, COMPANY_ID);
        ReflectionTestUtils.setField(invoice, "id", INVOICE_ID);
        invoice.addLine(SalesInvoiceLine.create(
                1, ITEM_ID, "ITM-6286", "Sunflower Cooking Oil (1L)", "BTL",
                new BigDecimal("5"), new BigDecimal("500"), BigDecimal.ZERO,
                VatType.TAXABLE, new BigDecimal("13"), null, null, BigDecimal.ZERO));
        invoice.getLines().get(0).assignFreeQty(new BigDecimal("1"));
        return invoice;
    }

    private SalesInvoice draftInvoiceWithoutDelivery() {
        SalesInvoice invoice = SalesInvoice.draft(
                SalesInvoice.newDraftNumber(), SALES_ORDER_ID, "SO-000001", null, null,
                55L, "C-55", "Buyer", "601234567", LocalDate.now(), LocalDate.now(),
                true, SalesInvoiceType.TAX_INVOICE, "NPR", 1L, 1L, null);
        invoice.assignScope(TENANT_ID, COMPANY_ID);
        ReflectionTestUtils.setField(invoice, "id", INVOICE_ID);
        invoice.addLine(SalesInvoiceLine.create(
                1, ITEM_ID, "ITM-6286", "Sunflower Cooking Oil (1L)", "BTL",
                new BigDecimal("5"), new BigDecimal("500"), BigDecimal.ZERO,
                VatType.TAXABLE, new BigDecimal("13"), null, null, BigDecimal.ZERO));
        invoice.getLines().get(0).assignFreeQty(new BigDecimal("1"));
        return invoice;
    }

    private SalesDelivery postedDeliveryWithBatch() {
        SalesDelivery delivery = SalesDelivery.draft(
                "DEL-000001", SALES_ORDER_ID, "SO-000001",
                55L, "C-55", "Buyer", 20L, "WH-MAIN", "Main Store",
                LocalDate.now(), 1L, 1L, "Delivery");
        delivery.assignScope(TENANT_ID, COMPANY_ID);
        ReflectionTestUtils.setField(delivery, "id", DELIVERY_ID);
        SalesDeliveryLine line = SalesDeliveryLine.create(
                1, 1, ITEM_ID, "ITM-6286", "Sunflower Cooking Oil (1L)", "BTL",
                new BigDecimal("5"), new BigDecimal("1"), "Delivery", BATCH, LocalDate.of(2027, 12, 31));
        delivery.addLine(line);
        delivery.post("user-1");
        return delivery;
    }

    @Test
    @DisplayName("Sanity: the posted delivery test fixture is actually POSTED and carries the batch")
    void postedDeliveryFixtureIsPosted() {
        SalesDelivery delivery = postedDeliveryWithBatch();
        assertThat(delivery.getStatus()).isEqualTo(DeliveryStatus.POSTED);
        assertThat(delivery.getLines().get(0).getBatchNumber()).isEqualTo(BATCH);
        assertThat(delivery.getLines().get(0).getExpiryDate()).isEqualTo(LocalDate.of(2027, 12, 31));
    }
}