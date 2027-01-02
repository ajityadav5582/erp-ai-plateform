package com.erp.business.sales.invoice;

import com.erp.business.inventory.interfaces.batch.BatchSerialTrackingService;
import com.erp.business.inventory.interfaces.batch.OutboundLotAllocation;
import com.erp.business.inventory.interfaces.batch.OutboundLotRequest;
import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementBatchResponse;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.inventory.interfaces.tax.TaxRateService;
import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.business.sales.customer.CustomerCreditService;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.delivery.SalesDeliveryServiceImpl;
import com.erp.business.sales.delivery.domain.SalesDelivery;
import com.erp.business.sales.delivery.dto.CreateDeliveryRequest;
import com.erp.business.sales.delivery.dto.DeliveryLineRequest;
import com.erp.business.sales.delivery.dto.SalesDeliveryResponse;
import com.erp.business.sales.delivery.infrastructure.persistence.SalesDeliveryRepository;
import com.erp.business.sales.delivery.mapper.SalesDeliveryMapper;
import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.sales.invoice.dto.CreateDirectSalesInvoiceRequest;
import com.erp.business.sales.invoice.dto.InvoiceLineRequest;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.invoice.mapper.SalesInvoiceMapper;
import com.erp.business.sales.invoice.mapper.TaxInvoiceMapper;
import com.erp.business.sales.salesorder.SalesOrderService;
import com.erp.business.sales.shared.numbering.SalesDocumentNumberService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erpai.integration.ird.outbox.service.IrdOutboxService;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SalesFreeQtyTest {

    @Test
    @DisplayName("Direct sales invoice with qty=10 & freeQty=2 computes VAT on 10 billed units while deducting 12 from stock")
    void directSalesInvoiceDeductsBilledPlusFreeWhileTaxingOnlyBilled() {
        SalesInvoiceRepository invoiceRepo = mock(SalesInvoiceRepository.class);
        SalesOrderService orderService = mock(SalesOrderService.class);
        ItemService itemService = mock(ItemService.class);
        CustomerRepository customerRepo = mock(CustomerRepository.class);
        SalesInvoiceMapper mapper = new SalesInvoiceMapper();
        TaxInvoiceMapper taxMapper = mock(TaxInvoiceMapper.class);
        SalesDocumentNumberService numberService = mock(SalesDocumentNumberService.class);
        BusinessContextAccessor context = mock(BusinessContextAccessor.class);
        CompanyRepository companyRepo = mock(CompanyRepository.class);
        TaxRateService taxRateService = mock(TaxRateService.class);
        IrdOutboxService irdOutboxService = mock(IrdOutboxService.class);
        StockMovementService stockMovementService = mock(StockMovementService.class);
        CustomerCreditService creditService = mock(CustomerCreditService.class);
        BatchSerialTrackingService batchService = mock(BatchSerialTrackingService.class);

        SalesInvoiceServiceImpl service = new SalesInvoiceServiceImpl(
                invoiceRepo, orderService, itemService, customerRepo, mapper, taxMapper,
                numberService, context, companyRepo, taxRateService, irdOutboxService,
                stockMovementService, creditService);
        service.setBatchSerialTrackingService(batchService);

        when(context.getUserId()).thenReturn("seller-1");
        when(context.findFiscalYearId()).thenReturn(3L);
        when(numberService.nextFormattedNumber(any(), any(), any(), any(), any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn("SI-2083/84-0001");

        Company company = mock(Company.class);
        when(company.isVatEffectiveAsOf(any())).thenReturn(true);
        when(companyRepo.findById(10L)).thenReturn(Optional.of(company));

        ItemService.ItemResponse item = mock(ItemService.ItemResponse.class);
        when(item.getId()).thenReturn(50L);
        when(item.getSku()).thenReturn("SKU-50");
        when(item.getName()).thenReturn("Demo Soap");
        when(item.getIsStockable()).thenReturn(true);
        when(item.getItemType()).thenReturn("GOODS");
        when(item.getIsPurchasable()).thenReturn(true);
        when(itemService.findById(50L)).thenReturn(Optional.of(item));

        when(batchService.allocateOutbound(any())).thenReturn(
                new OutboundLotAllocation("BATCH-FEFO-1", LocalDate.of(2027, 6, 30), null, null));
        when(invoiceRepo.save(any(SalesInvoice.class))).thenAnswer(inv -> {
            SalesInvoice s = inv.getArgument(0);
            if (s.getId() == null) ReflectionTestUtils.setField(s, "id", 99L);
            return s;
        });

        InvoiceLineRequest lineReq = new InvoiceLineRequest(
                50L, "PCS", new BigDecimal("10"), new BigDecimal("100"), BigDecimal.ZERO,
                VatType.TAXABLE, new BigDecimal("13"), "Buy 10 get 2 free", false, BigDecimal.ZERO,
                null, null, new BigDecimal("2"));

        CreateDirectSalesInvoiceRequest req = new CreateDirectSalesInvoiceRequest(
                null, "Walk-in", null, 5L, 20L, LocalDate.of(2026, 12, 10),
                null, true, "CASH", null, null, List.of(lineReq), null, null, null, LocalDate.of(2026, 12, 10));

        var response = service.createDirectInvoice(1L, 10L, req);

        assertThat(response.subtotalAmount()).isEqualByComparingTo("1000.0000");
        assertThat(response.vatAmount()).isEqualByComparingTo("130.0000");
        assertThat(response.totalAmount()).isEqualByComparingTo("1130.0000");
        assertThat(response.lines().get(0).quantity()).isEqualByComparingTo("10.000000");
        assertThat(response.lines().get(0).freeQty()).isEqualByComparingTo("2.000000");
        assertThat(response.lines().get(0).batchNumber()).isEqualTo("BATCH-FEFO-1");

        ArgumentCaptor<OutboundLotRequest> lotCaptor = ArgumentCaptor.forClass(OutboundLotRequest.class);
        verify(batchService).allocateOutbound(lotCaptor.capture());
        assertThat(lotCaptor.getValue().quantity()).isEqualByComparingTo("12.000000");

        ArgumentCaptor<StockReceiptRequest> stockCaptor = ArgumentCaptor.forClass(StockReceiptRequest.class);
        verify(stockMovementService).postIssue(stockCaptor.capture());
        StockMovementLineRequest stockLine = stockCaptor.getValue().lines().get(0);
        assertThat(stockLine.quantity()).isEqualByComparingTo("12.000000");
        assertThat(stockLine.effectiveFreeQty()).isEqualByComparingTo("2.000000");
        assertThat(stockLine.batchNumber()).isEqualTo("BATCH-FEFO-1");
    }

    @Test
    @DisplayName("SalesDelivery posts outbound 12 (10 + 2 free) and records only 10 delivered on SalesOrder")
    void salesDeliveryDeductsPhysicalQtyWhileRecordingBilledDeliveryOnOrder() {
        SalesDeliveryRepository deliveryRepo = mock(SalesDeliveryRepository.class);
        SalesOrderService orderService = mock(SalesOrderService.class);
        ItemService itemService = mock(ItemService.class);
        StockMovementService stockMovementService = mock(StockMovementService.class);
        SalesDeliveryMapper mapper = new SalesDeliveryMapper();
        SalesDocumentNumberService numberService = mock(SalesDocumentNumberService.class);
        BusinessContextAccessor context = mock(BusinessContextAccessor.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        WarehouseService warehouseService = mock(WarehouseService.class);
        BatchSerialTrackingService batchService = mock(BatchSerialTrackingService.class);

        SalesDeliveryServiceImpl service = new SalesDeliveryServiceImpl(
                deliveryRepo, orderService, itemService, stockMovementService,
                mapper, numberService, context, publisher);
        service.setWarehouseService(warehouseService);
        service.setBatchSerialTrackingService(batchService);

        when(context.getUserId()).thenReturn("dispatcher-1");

        SalesDelivery delivery = SalesDelivery.draft(
                "DEL-001", 70L, "SO-007", 8L, "C-8", "Customer 8",
                20L, "WH-1", "Main WH", LocalDate.of(2026, 12, 10), 3L, 5L, "Bonus scheme");
        delivery.assignScope(1L, 10L);
        ReflectionTestUtils.setField(delivery, "id", 88L);
        delivery.addLine(com.erp.business.sales.delivery.domain.SalesDeliveryLine.create(
                1, 1, 50L, "SKU-50", "Demo Soap", "PCS",
                new BigDecimal("10"), new BigDecimal("2"), "Promo", null, null));

        when(deliveryRepo.findByTenantIdAndCompanyIdAndId(1L, 10L, 88L)).thenReturn(Optional.of(delivery));
        WarehouseService.WarehouseResponse wh = mock(WarehouseService.WarehouseResponse.class);
        when(wh.getBranchId()).thenReturn(5L);
        when(warehouseService.findById(20L)).thenReturn(Optional.of(wh));
        when(batchService.allocateOutbound(any())).thenReturn(
                new OutboundLotAllocation("BATCH-DEL-1", LocalDate.of(2027, 8, 15), null, null));
        when(deliveryRepo.save(any(SalesDelivery.class))).thenAnswer(inv -> inv.getArgument(0));
        when(stockMovementService.postIssue(any())).thenReturn(
                new StockMovementBatchResponse("SALES_DELIVERY", 88L, 1, false, List.of(1L), BigDecimal.ZERO));

        SalesDeliveryResponse resp = service.postDelivery(1L, 10L, 88L);

        assertThat(resp.lines().get(0).quantity()).isEqualByComparingTo("10.000000");
        assertThat(resp.lines().get(0).freeQty()).isEqualByComparingTo("2.000000");
        assertThat(resp.lines().get(0).batchNumber()).isEqualTo("BATCH-DEL-1");

        ArgumentCaptor<OutboundLotRequest> lotCaptor = ArgumentCaptor.forClass(OutboundLotRequest.class);
        verify(batchService).allocateOutbound(lotCaptor.capture());
        assertThat(lotCaptor.getValue().quantity()).isEqualByComparingTo("12.000000");
        // The delivery passes its warehouse so FEFO can resolve the batch row's branch.
        assertThat(lotCaptor.getValue().warehouseId()).isEqualTo(20L);

        ArgumentCaptor<StockReceiptRequest> stockCaptor = ArgumentCaptor.forClass(StockReceiptRequest.class);
        verify(stockMovementService).postIssue(stockCaptor.capture());
        assertThat(stockCaptor.getValue().lines().get(0).quantity()).isEqualByComparingTo("12.000000");
        assertThat(stockCaptor.getValue().lines().get(0).effectiveFreeQty()).isEqualByComparingTo("2.000000");

        verify(orderService).recordDelivery(1L, 10L, 70L, 1, new BigDecimal("10.000000"));
    }
}
