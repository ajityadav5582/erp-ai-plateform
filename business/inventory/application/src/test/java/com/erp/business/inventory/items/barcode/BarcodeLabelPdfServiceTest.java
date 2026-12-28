package com.erp.business.inventory.items.barcode;

import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.TaxabilityType;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.domain.UnitDimension;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BarcodeLabelPdfServiceTest {

    private ItemRepository itemRepository;
    private CompanyRepository companyRepository;
    private InStoreBarcodeService inStoreBarcodeService;
    private BarcodeLabelPdfService pdfService;

    private Item itemWithBarcode;
    private Item itemWithoutBarcode;

    @BeforeEach
    void setUp() {
        itemRepository = mock(ItemRepository.class);
        companyRepository = mock(CompanyRepository.class);
        inStoreBarcodeService = mock(InStoreBarcodeService.class);
        pdfService = new BarcodeLabelPdfService(itemRepository, companyRepository, inStoreBarcodeService);

        Unit unit = Unit.create(1L, 10L, "Piece", "PCS", UnitDimension.COUNT, "pc", 0, null, null, false);

        itemWithBarcode = Item.builder()
                .sku("SKU-101")
                .barcode(InStoreBarcodeServiceImpl.formatEan13FromSequence(42L))
                .nameEn("Masala Tea 250g")
                .uom(unit)
                .taxabilityType(TaxabilityType.TAXABLE)
                .vatRate(new BigDecimal("13.00"))
                .sellingPrice(new BigDecimal("100.00"))
                .isVatInclusive(false)
                .build();
        itemWithBarcode.assignScope(1L, 10L);
        ReflectionTestUtils.setField(itemWithBarcode, "id", 101L);

        itemWithoutBarcode = Item.builder()
                .sku("SKU-102")
                .barcode(null)
                .nameEn("Artisan Honey 500g")
                .uom(unit)
                .taxabilityType(TaxabilityType.EXEMPT)
                .vatRate(BigDecimal.ZERO)
                .sellingPrice(new BigDecimal("450.00"))
                .build();
        itemWithoutBarcode.assignScope(1L, 10L);
        ReflectionTestUtils.setField(itemWithoutBarcode, "id", 102L);

        when(itemRepository.findByTenantIdAndCompanyIdAndId(1L, 10L, 101L)).thenReturn(Optional.of(itemWithBarcode));
        when(itemRepository.findByTenantIdAndCompanyIdAndId(1L, 10L, 102L)).thenReturn(Optional.of(itemWithoutBarcode));
        when(itemRepository.save(any(Item.class))).thenAnswer(inv -> inv.getArgument(0));

        Company vatCompany = Company.create(1L, "C1", "Himalayan Store");
        vatCompany.updateVatRegistered(true);
        when(companyRepository.findById(10L)).thenReturn(Optional.of(vatCompany));
    }

    @Test
    @DisplayName("Renders valid PDF for A4_24UP sheet and auto-generates missing 20... EAN-13 barcodes")
    void generatesValidA424UpPdfWithAutoGenerate() {
        String generated = InStoreBarcodeServiceImpl.formatEan13FromSequence(99L);
        when(inStoreBarcodeService.generateNextEan13(1L, 10L)).thenReturn(generated);

        BarcodeLabelsPdfRequest req = new BarcodeLabelsPdfRequest(
                List.of(
                        new BarcodeLabelsPdfRequest.LabelItemRequest(101L, 3),
                        new BarcodeLabelsPdfRequest.LabelItemRequest(102L, 2)
                ),
                BarcodeLabelPaperFormat.A4_24UP,
                true,
                true
        );

        byte[] pdf = pdfService.generateLabelsPdf(1L, 10L, req);

        assertThat(pdf).isNotEmpty();
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThat(itemWithoutBarcode.getBarcode()).isEqualTo(generated);
        verify(itemRepository).save(itemWithoutBarcode);
    }

    @Test
    @DisplayName("Renders valid PDF for ROLL_50X25 thermal roll format")
    void generatesValidRoll50x25Pdf() {
        BarcodeLabelsPdfRequest req = new BarcodeLabelsPdfRequest(
                List.of(new BarcodeLabelsPdfRequest.LabelItemRequest(101L, 4)),
                BarcodeLabelPaperFormat.ROLL_50X25,
                false,
                false
        );

        byte[] pdf = pdfService.generateLabelsPdf(1L, 10L, req);

        assertThat(pdf).isNotEmpty();
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }
}
