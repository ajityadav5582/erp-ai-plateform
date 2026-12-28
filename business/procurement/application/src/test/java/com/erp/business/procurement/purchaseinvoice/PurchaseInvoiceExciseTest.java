package com.erp.business.procurement.purchaseinvoice;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.supplier.SupplierService;
import com.erp.business.inventory.interfaces.tax.TaxRateService;
import com.erp.business.procurement.goodsreceipt.GoodsReceiptService;
import com.erp.business.procurement.goodsreceipt.infrastructure.persistence.GoodsReceiptRepository;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceType;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseTaxCategory;
import com.erp.business.procurement.purchaseinvoice.dto.CreateInvoiceRequest;
import com.erp.business.procurement.purchaseinvoice.dto.PurchaseInvoiceResponse;
import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.shared.event.PurchaseInvoicePostedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PurchaseInvoiceExciseTest {

    @Test
    @DisplayName("Purchase lines split claimable (exciseClaimBack=true) vs capitalized (exciseClaimBack=false) excise and include excise in VAT base")
    void purchaseExciseClaimBackAndCapitalizedEvent() {
        PurchaseInvoiceRepository invoiceRepo = mock(PurchaseInvoiceRepository.class);
        GoodsReceiptRepository receiptRepo = mock(GoodsReceiptRepository.class);
        ItemService itemService = mock(ItemService.class);
        SupplierService supplierService = mock(SupplierService.class);
        TaxRateService taxRateService = mock(TaxRateService.class);
        GoodsReceiptService goodsReceiptService = mock(GoodsReceiptService.class);
        ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
        BusinessContextAccessor context = mock(BusinessContextAccessor.class);

        when(context.findFiscalYearId()).thenReturn(1L);

        SupplierService.SupplierResponse supplier = mock(SupplierService.SupplierResponse.class);
        when(supplier.getId()).thenReturn(5L);
        when(supplier.getCode()).thenReturn("SUP-RAW");
        when(supplier.getName()).thenReturn("Excise Spirit Supplier");
        when(supplier.getVatRegistrationStatus()).thenReturn("VAT_REGISTERED");
        when(supplier.getTaxNumber()).thenReturn("601234567");
        when(supplierService.findById(5L)).thenReturn(Optional.of(supplier));

        ItemService.ItemResponse item = mock(ItemService.ItemResponse.class);
        when(item.getId()).thenReturn(30L);
        when(item.getSku()).thenReturn("RAW-ALC");
        when(item.getName()).thenReturn("Neutral Alcohol");
        when(item.getUnitCode()).thenReturn("LTR");
        when(item.getTaxabilityType()).thenReturn("TAXABLE");
        when(item.getVatRate()).thenReturn(new BigDecimal("13.00"));
        when(item.getIsVatInclusive()).thenReturn(false);
        when(itemService.findById(30L)).thenReturn(Optional.of(item));

        when(invoiceRepo.existsByTenantIdAndCompanyIdAndSupplierIdAndInvoiceNumber(1L, 1L, 5L, "PB-EXC-01"))
                .thenReturn(false);
        when(invoiceRepo.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        PurchaseInvoiceServiceImpl service = new PurchaseInvoiceServiceImpl(
                invoiceRepo, receiptRepo, itemService, supplierService, taxRateService,
                goodsReceiptService, eventPublisher, context);

        CreateInvoiceRequest.Line claimableLine = new CreateInvoiceRequest.Line(
                null, 30L, "RAW-ALC", "Neutral Alcohol", "LTR",
                new BigDecimal("10"), new BigDecimal("100.00"), BigDecimal.ZERO,
                new BigDecimal("13.00"), "Claimable raw input", PurchaseTaxCategory.TAXABLE,
                new BigDecimal("100.00"), true);

        CreateInvoiceRequest.Line capitalizedLine = new CreateInvoiceRequest.Line(
                null, 30L, "RAW-ALC", "Packaging", "LTR",
                new BigDecimal("10"), new BigDecimal("100.00"), BigDecimal.ZERO,
                new BigDecimal("13.00"), "Non-claimable excise", PurchaseTaxCategory.TAXABLE,
                new BigDecimal("50.00"), false);

        CreateInvoiceRequest req = new CreateInvoiceRequest(
                null, PurchaseInvoiceType.DIRECT, 5L, 1L, 1L, "NPR",
                "PB-EXC-01", LocalDate.now(), LocalDate.now().plusDays(15),
                false, BigDecimal.ZERO, List.of(claimableLine, capitalizedLine), "Purchase excise");

        PurchaseInvoiceResponse response = service.create(1L, 1L, req);

        // Net = 2000; excise = 150; VAT = 13% * (1100 + 1050) = 279.50; Total = 2429.50
        assertThat(response.subtotalAmount()).isEqualByComparingTo("2000.0000");
        assertThat(response.taxAmount()).isEqualByComparingTo("279.5000");
        assertThat(response.totalAmount()).isEqualByComparingTo("2429.5000");
        assertThat(response.lines().get(0).exciseAmount()).isEqualByComparingTo("100.00");
        assertThat(response.lines().get(0).exciseClaimBack()).isTrue();
        assertThat(response.lines().get(1).exciseAmount()).isEqualByComparingTo("50.00");
        assertThat(response.lines().get(1).exciseClaimBack()).isFalse();

        ArgumentCaptor<PurchaseInvoicePostedEvent> captor = ArgumentCaptor.forClass(PurchaseInvoicePostedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().claimableExciseAmount()).isEqualByComparingTo("100.00");
        assertThat(captor.getValue().nonClaimableExciseAmount()).isEqualByComparingTo("50.00");
    }
}
