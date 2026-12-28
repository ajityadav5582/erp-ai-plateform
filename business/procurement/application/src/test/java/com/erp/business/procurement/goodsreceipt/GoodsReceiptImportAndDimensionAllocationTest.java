package com.erp.business.procurement.goodsreceipt;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.supplier.SupplierService;
import com.erp.business.inventory.interfaces.tax.TaxRateService;
import com.erp.business.inventory.interfaces.unit.UnitService;
import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.business.procurement.goodsreceipt.domain.GoodsReceipt;
import com.erp.business.procurement.goodsreceipt.domain.GoodsReceiptLine;
import com.erp.business.procurement.goodsreceipt.domain.GoodsReceiptStatus;
import com.erp.business.procurement.goodsreceipt.domain.LandedCostAllocationMethod;
import com.erp.business.procurement.goodsreceipt.dto.AllocateLandedCostRequest;
import com.erp.business.procurement.goodsreceipt.dto.LandedCostItemRequest;
import com.erp.business.procurement.goodsreceipt.dto.LandedCostResponse;
import com.erp.business.procurement.goodsreceipt.infrastructure.persistence.GoodsReceiptLandedCostRepository;
import com.erp.business.procurement.goodsreceipt.infrastructure.persistence.GoodsReceiptRepository;
import com.erp.business.procurement.purchaseinvoice.PurchaseInvoiceServiceImpl;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoiceType;
import com.erp.business.procurement.purchaseinvoice.domain.PurchaseTaxCategory;
import com.erp.business.procurement.purchaseinvoice.dto.CreateInvoiceRequest;
import com.erp.business.procurement.purchaseinvoice.dto.PurchaseInvoiceResponse;
import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceRepository;
import com.erp.business.procurement.purchaseorder.infrastructure.persistence.PurchaseOrderRepository;
import com.erp.business.procurement.shared.infrastructure.persistence.ProcurementDocumentSequenceRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GoodsReceiptImportAndDimensionAllocationTest {

    private GoodsReceiptServiceImpl createReceiptService(
            GoodsReceiptRepository receiptRepo,
            GoodsReceiptLandedCostRepository landedCostRepo,
            StockMovementService stockMovementService) {
        return new GoodsReceiptServiceImpl(
                receiptRepo,
                mock(PurchaseInvoiceRepository.class),
                mock(PurchaseOrderRepository.class),
                mock(ProcurementDocumentSequenceRepository.class),
                mock(UnitService.class),
                mock(WarehouseService.class),
                stockMovementService,
                landedCostRepo,
                mock(ApplicationEventPublisher.class),
                null);
    }

    private GoodsReceipt receiptWithLines(GoodsReceiptLine... grLines) {
        GoodsReceipt receipt = GoodsReceipt.builder()
                .grnNumber("GRN-IMP-01")
                .purchaseOrderId(10L)
                .poNumber("PO-IMP-01")
                .receiptDate(LocalDate.of(2026, 12, 20))
                .supplierId(20L)
                .supplierCode("SUP-IMP")
                .supplierName("Shenzhen Trading Co.")
                .warehouseId(100L)
                .status(GoodsReceiptStatus.POSTED)
                .lines(new ArrayList<>(List.of(grLines)))
                .build();
        receipt.assignScope(1L, 10L);
        ReflectionTestUtils.setField(receipt, "id", 50L);
        return receipt;
    }

    @Test
    void allocatesFreightByVolume75And25AndUpdatesStockBalance() {
        GoodsReceiptRepository receiptRepo = mock(GoodsReceiptRepository.class);
        GoodsReceiptLandedCostRepository landedCostRepo = mock(GoodsReceiptLandedCostRepository.class);
        StockMovementService stockMovementService = mock(StockMovementService.class);
        GoodsReceiptServiceImpl service = createReceiptService(receiptRepo, landedCostRepo, stockMovementService);

        GoodsReceiptLine line1 = GoodsReceiptLine.builder()
                .lineNumber(1).purchaseOrderLineId(1L).itemId(201L).itemCode("A").itemName("Item A").uomCode("PCS")
                .receivedQuantity(new BigDecimal("10")).unitPrice(new BigDecimal("100")).lineAmount(new BigDecimal("1000"))
                .warehouseId(100L).customsDuty(new BigDecimal("100"))
                .volumeCbm(new BigDecimal("6.0000")).weightKg(BigDecimal.ZERO)
                .landedCostAllocated(BigDecimal.ZERO).effectiveUnitCost(new BigDecimal("110.0000")).build();

        GoodsReceiptLine line2 = GoodsReceiptLine.builder()
                .lineNumber(2).purchaseOrderLineId(2L).itemId(202L).itemCode("B").itemName("Item B").uomCode("PCS")
                .receivedQuantity(new BigDecimal("10")).unitPrice(new BigDecimal("200")).lineAmount(new BigDecimal("2000"))
                .warehouseId(100L).customsDuty(BigDecimal.ZERO)
                .volumeCbm(new BigDecimal("2.0000")).weightKg(BigDecimal.ZERO)
                .landedCostAllocated(BigDecimal.ZERO).effectiveUnitCost(new BigDecimal("200.0000")).build();

        GoodsReceipt receipt = receiptWithLines(line1, line2);
        when(receiptRepo.findByTenantIdAndCompanyIdAndId(1L, 10L, 50L)).thenReturn(Optional.of(receipt));
        when(landedCostRepo.findByTenantIdAndCompanyIdAndGoodsReceiptId(1L, 10L, 50L)).thenReturn(List.of());
        when(landedCostRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(receiptRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        LandedCostResponse response = service.allocateLandedCosts(
                1L, 10L, 50L,
                new AllocateLandedCostRequest(
                        LandedCostAllocationMethod.BY_VOLUME,
                        List.of(new LandedCostItemRequest("FREIGHT", new BigDecimal("1000.00"), null, null, null, "Sea Freight"))),
                "admin");

        assertThat(response.totalLandedCostAllocated()).isEqualByComparingTo("1000.00");
        assertThat(line1.getLandedCostAllocated()).isEqualByComparingTo("750.0000");
        assertThat(line2.getLandedCostAllocated()).isEqualByComparingTo("250.0000");
        // Line 1 stock cost = supplier 100 + (duty 100 + freight 750)/10 = 185.0000
        assertThat(line1.getEffectiveUnitCost()).isEqualByComparingTo("185.0000");
        // Line 2 stock cost = supplier 200 + 250/10 = 225.0000
        assertThat(line2.getEffectiveUnitCost()).isEqualByComparingTo("225.0000");

        verify(stockMovementService).allocateLandedCostToBalance(
                eq(1L), eq(10L), eq(100L), eq(201L), eq("PCS"), eq(new BigDecimal("10")), eq(new BigDecimal("750.0000")));
        verify(stockMovementService).allocateLandedCostToBalance(
                eq(1L), eq(10L), eq(100L), eq(202L), eq("PCS"), eq(new BigDecimal("10")), eq(new BigDecimal("250.0000")));
    }

    @Test
    void allocatesAirFreightByWeightProportionally() {
        GoodsReceiptRepository receiptRepo = mock(GoodsReceiptRepository.class);
        GoodsReceiptLandedCostRepository landedCostRepo = mock(GoodsReceiptLandedCostRepository.class);
        StockMovementService stockMovementService = mock(StockMovementService.class);
        GoodsReceiptServiceImpl service = createReceiptService(receiptRepo, landedCostRepo, stockMovementService);

        GoodsReceiptLine line1 = GoodsReceiptLine.builder()
                .lineNumber(1).purchaseOrderLineId(1L).itemId(201L).itemCode("A").itemName("Light Electronics").uomCode("PCS")
                .receivedQuantity(new BigDecimal("5")).unitPrice(new BigDecimal("100")).lineAmount(new BigDecimal("500"))
                .warehouseId(100L).customsDuty(BigDecimal.ZERO)
                .volumeCbm(BigDecimal.ZERO).weightKg(new BigDecimal("30.0000"))
                .landedCostAllocated(BigDecimal.ZERO).effectiveUnitCost(new BigDecimal("100.0000")).build();

        GoodsReceiptLine line2 = GoodsReceiptLine.builder()
                .lineNumber(2).purchaseOrderLineId(2L).itemId(202L).itemCode("B").itemName("Heavy Motors").uomCode("PCS")
                .receivedQuantity(new BigDecimal("5")).unitPrice(new BigDecimal("100")).lineAmount(new BigDecimal("500"))
                .warehouseId(100L).customsDuty(BigDecimal.ZERO)
                .volumeCbm(BigDecimal.ZERO).weightKg(new BigDecimal("70.0000"))
                .landedCostAllocated(BigDecimal.ZERO).effectiveUnitCost(new BigDecimal("100.0000")).build();

        GoodsReceipt receipt = receiptWithLines(line1, line2);
        when(receiptRepo.findByTenantIdAndCompanyIdAndId(1L, 10L, 50L)).thenReturn(Optional.of(receipt));
        when(landedCostRepo.findByTenantIdAndCompanyIdAndGoodsReceiptId(1L, 10L, 50L)).thenReturn(List.of());
        when(landedCostRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(receiptRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.allocateLandedCosts(
                1L, 10L, 50L,
                new AllocateLandedCostRequest(
                        LandedCostAllocationMethod.BY_WEIGHT,
                        List.of(new LandedCostItemRequest("FREIGHT", new BigDecimal("500.00"), null, null, null, "Air Freight"))),
                "admin");

        assertThat(line1.getLandedCostAllocated()).isEqualByComparingTo("150.0000");
        assertThat(line2.getLandedCostAllocated()).isEqualByComparingTo("350.0000");
    }

    @Test
    void rejectsZeroVolumeOrWeightWithValidationException() {
        GoodsReceiptRepository receiptRepo = mock(GoodsReceiptRepository.class);
        GoodsReceiptLandedCostRepository landedCostRepo = mock(GoodsReceiptLandedCostRepository.class);
        StockMovementService stockMovementService = mock(StockMovementService.class);
        GoodsReceiptServiceImpl service = createReceiptService(receiptRepo, landedCostRepo, stockMovementService);

        GoodsReceiptLine line = GoodsReceiptLine.builder()
                .lineNumber(1).purchaseOrderLineId(1L).itemId(201L).itemCode("A").itemName("Item").uomCode("PCS")
                .receivedQuantity(new BigDecimal("5")).unitPrice(new BigDecimal("100")).lineAmount(new BigDecimal("500"))
                .warehouseId(100L).volumeCbm(BigDecimal.ZERO).weightKg(BigDecimal.ZERO)
                .landedCostAllocated(BigDecimal.ZERO).effectiveUnitCost(new BigDecimal("100")).build();

        GoodsReceipt receipt = receiptWithLines(line);
        when(receiptRepo.findByTenantIdAndCompanyIdAndId(1L, 10L, 50L)).thenReturn(Optional.of(receipt));
        when(landedCostRepo.findByTenantIdAndCompanyIdAndGoodsReceiptId(1L, 10L, 50L)).thenReturn(List.of());
        when(landedCostRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> service.allocateLandedCosts(
                1L, 10L, 50L,
                new AllocateLandedCostRequest(
                        LandedCostAllocationMethod.BY_VOLUME,
                        List.of(new LandedCostItemRequest("FREIGHT", new BigDecimal("100"), null, null, null, null))),
                "admin"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("BY_VOLUME");

        assertThatThrownBy(() -> service.allocateLandedCosts(
                1L, 10L, 50L,
                new AllocateLandedCostRequest(
                        LandedCostAllocationMethod.BY_WEIGHT,
                        List.of(new LandedCostItemRequest("FREIGHT", new BigDecimal("100"), null, null, null, null))),
                "admin"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("BY_WEIGHT");
    }

    @Test
    void importPurchaseComputesVatOnCustomsValuePlusDutyWhileDomesticRemainsUnchanged() {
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
        when(supplier.getCode()).thenReturn("SUP-IMP");
        when(supplier.getName()).thenReturn("Foreign Exporter");
        when(supplier.getVatRegistrationStatus()).thenReturn("UNREGISTERED");
        when(supplierService.findById(5L)).thenReturn(Optional.of(supplier));

        ItemService.ItemResponse item = mock(ItemService.ItemResponse.class);
        when(item.getId()).thenReturn(30L);
        when(item.getSku()).thenReturn("MACH-1");
        when(item.getName()).thenReturn("CNC Machine");
        when(item.getUnitCode()).thenReturn("PCS");
        when(item.getTaxabilityType()).thenReturn("TAXABLE");
        when(item.getVatRate()).thenReturn(new BigDecimal("13.00"));
        when(item.getIsVatInclusive()).thenReturn(false);
        when(itemService.findById(30L)).thenReturn(Optional.of(item));

        when(invoiceRepo.existsByTenantIdAndCompanyIdAndSupplierIdAndInvoiceNumber(any(), any(), any(), any()))
                .thenReturn(false);
        when(invoiceRepo.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        PurchaseInvoiceServiceImpl invoiceService = new PurchaseInvoiceServiceImpl(
                invoiceRepo, receiptRepo, itemService, supplierService, taxRateService,
                goodsReceiptService, eventPublisher, context);

        // Supplier line amount = 10 * 100 = 1000.00; Customs Value = 1500.00; Customs Duty = 300.00; Excise = 200.00
        // Import VAT = 13% * (1500 + 300 + 200) = 13% * 2000 = 260.00
        CreateInvoiceRequest.Line importLine = new CreateInvoiceRequest.Line(
                null, 30L, "MACH-1", "CNC Machine", "PCS",
                new BigDecimal("10"), new BigDecimal("100.00"), BigDecimal.ZERO,
                new BigDecimal("13.00"), "Imported Machinery", PurchaseTaxCategory.TAXABLE,
                new BigDecimal("200.00"), false,
                new BigDecimal("1500.00"), new BigDecimal("300.00"), BigDecimal.ZERO, BigDecimal.ZERO);

        CreateInvoiceRequest importReq = new CreateInvoiceRequest(
                null, PurchaseInvoiceType.DIRECT, 5L, 1L, 1L, "NPR",
                "IMP-PI-001", LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 30),
                false, BigDecimal.ZERO, List.of(importLine), "Pragyapan Patra import",
                true, "CUS-2083-00123", LocalDate.of(2026, 12, 19), null);

        PurchaseInvoiceResponse importResp = invoiceService.create(1L, 1L, importReq);

        assertThat(importResp.isImport()).isTrue();
        assertThat(importResp.customsDeclarationNo()).isEqualTo("CUS-2083-00123");
        assertThat(importResp.subtotalAmount()).isEqualByComparingTo("1000.0000");
        assertThat(importResp.taxAmount()).isEqualByComparingTo("260.0000");
        // Total = 1000 (supplier) + 300 (duty) + 200 (excise) + 260 (VAT) = 1760.0000
        assertThat(importResp.totalAmount()).isEqualByComparingTo("1760.0000");

        // Domestic request without import flag: VAT on supplier net (1000 + excise 200) = 156.00
        CreateInvoiceRequest.Line domesticLine = new CreateInvoiceRequest.Line(
                null, 30L, "MACH-1", "CNC Machine", "PCS",
                new BigDecimal("10"), new BigDecimal("100.00"), BigDecimal.ZERO,
                new BigDecimal("13.00"), "Domestic Purchase", PurchaseTaxCategory.TAXABLE,
                new BigDecimal("200.00"), false);

        CreateInvoiceRequest domesticReq = new CreateInvoiceRequest(
                null, PurchaseInvoiceType.DIRECT, 5L, 1L, 1L, "NPR",
                "DOM-PI-001", LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 30),
                false, BigDecimal.ZERO, List.of(domesticLine), "Domestic");

        PurchaseInvoiceResponse domesticResp = invoiceService.create(1L, 1L, domesticReq);
        assertThat(domesticResp.isImport()).isFalse();
        assertThat(domesticResp.subtotalAmount()).isEqualByComparingTo("1000.0000");
        assertThat(domesticResp.taxAmount()).isEqualByComparingTo("156.0000");
        assertThat(domesticResp.totalAmount()).isEqualByComparingTo("1356.0000");
    }
}
