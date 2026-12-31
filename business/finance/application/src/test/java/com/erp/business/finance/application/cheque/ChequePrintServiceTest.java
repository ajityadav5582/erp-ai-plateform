package com.erp.business.finance.application.cheque;

import com.erp.business.finance.application.pdc.PdcChequeRepository;
import com.erp.business.finance.domain.cheque.ChequeDateFormat;
import com.erp.business.finance.domain.cheque.ChequePrintTemplate;
import com.erp.business.finance.domain.pdc.PdcCheque;
import com.erp.business.finance.domain.pdc.PdcDirection;
import com.erp.business.finance.domain.pdc.PdcPartyType;
import com.erp.business.finance.domain.pdc.PdcSourceType;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.common.util.NepaliAmountWords;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChequePrintServiceTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 3L;

    @Mock
    private ChequePrintTemplateRepository templateRepository;
    @Mock
    private PdcChequeRepository pdcRepository;

    private ChequePrintServiceImpl service;
    private ChequePrintTemplate defaultTemplate;

    @BeforeEach
    void setUp() {
        service = new ChequePrintServiceImpl(templateRepository, pdcRepository);

        defaultTemplate = ChequePrintTemplate.create(
                TENANT_ID, COMPANY_ID,
                "Nabil Bank", "Nabil Bank Standard (CTS-2010)",
                new BigDecimal("203.00"), new BigDecimal("92.00"), ChequeDateFormat.DDMMYYYY,
                new BigDecimal("151.00"), new BigDecimal("11.50"),
                new BigDecimal("25.00"), new BigDecimal("27.00"), new BigDecimal("128.00"),
                new BigDecimal("34.00"), new BigDecimal("36.00"), new BigDecimal("112.00"),
                new BigDecimal("18.00"), new BigDecimal("44.00"),
                new BigDecimal("155.00"), new BigDecimal("41.00"),
                new BigDecimal("15.00"), new BigDecimal("11.00"),
                true, "system"
        );
        ReflectionTestUtils.setField(defaultTemplate, "id", 10L);

        lenient().when(templateRepository.findByTenantIdAndCompanyIdOrderByIsDefaultDescBankNameAsc(TENANT_ID, COMPANY_ID))
                .thenReturn(List.of(defaultTemplate));
        lenient().when(templateRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 10L))
                .thenReturn(Optional.of(defaultTemplate));
        lenient().when(templateRepository.findFirstByTenantIdAndCompanyIdAndIsDefaultTrueAndIsActiveTrue(TENANT_ID, COMPANY_ID))
                .thenReturn(Optional.of(defaultTemplate));
        lenient().when(pdcRepository.save(any(PdcCheque.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void nepaliAmountWords_formatsArabCroreLakhThousandAndPaisaCorrectly() {
        assertThat(NepaliAmountWords.toWords(BigDecimal.ZERO)).isEqualTo("Zero Only");
        assertThat(NepaliAmountWords.toWords(null)).isEqualTo("Zero Only");
        assertThat(NepaliAmountWords.toWords(new BigDecimal("125000.50")))
                .isEqualTo("One Lakh Twenty-Five Thousand and Fifty Paisa Only");
        assertThat(NepaliAmountWords.toWords(new BigDecimal("23405600.00")))
                .isEqualTo("Two Crore Thirty-Four Lakh Five Thousand Six Hundred Only");
        assertThat(NepaliAmountWords.toWords(new BigDecimal("1050000000.25"), "NPR"))
                .isEqualTo("One Arab Five Crore NPR and Twenty-Five Paisa Only");
    }

    @Test
    void printPdcChequePdf_generatesValidPdfAndIncrementsPrintCounter() {
        PdcCheque issuedPdc = PdcCheque.create(
                TENANT_ID, COMPANY_ID, 1L, 3L,
                PdcDirection.ISSUED, PdcSourceType.SUPPLIER_PAYMENT, 88L,
                "NBL-5501", LocalDate.of(2026, 9, 15),
                "Nabil Bank", null, PdcPartyType.SUPPLIER, 99L, "Himalayan Suppliers Pvt Ltd",
                1020L, new BigDecimal("245750.75"), null, "admin"
        );
        ReflectionTestUtils.setField(issuedPdc, "id", 501L);
        when(pdcRepository.findByIdForUpdate(TENANT_ID, COMPANY_ID, 501L)).thenReturn(Optional.of(issuedPdc));

        byte[] pdfBytes = service.printPdcChequePdf(
                TENANT_ID, COMPANY_ID, 501L, 10L, true, "Himalayan Suppliers", "admin");

        assertThat(pdfBytes).isNotEmpty();
        assertThat(new String(pdfBytes, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
        assertThat(issuedPdc.getChequePrintedCount()).isEqualTo(1);
        assertThat(issuedPdc.getChequePrintedAt()).isNotNull();
        assertThat(issuedPdc.getPayeeName()).isEqualTo("Himalayan Suppliers");
        assertThat(issuedPdc.getAcPayeeOnly()).isTrue();
        verify(pdcRepository).save(issuedPdc);
    }

    @Test
    void printPdcChequePdf_rejectsReceivedChequeAndSupportsCalibrationPreview() {
        PdcCheque receivedPdc = PdcCheque.create(
                TENANT_ID, COMPANY_ID, 1L, 3L,
                PdcDirection.RECEIVED, PdcSourceType.CUSTOMER_RECEIPT, 77L,
                "NIC-9001", LocalDate.of(2026, 9, 15),
                "NIC Asia", null, PdcPartyType.CUSTOMER, 42L, "Everest Traders",
                null, new BigDecimal("50000.00"), null, "admin"
        );
        ReflectionTestUtils.setField(receivedPdc, "id", 502L);
        when(pdcRepository.findByIdForUpdate(TENANT_ID, COMPANY_ID, 502L)).thenReturn(Optional.of(receivedPdc));

        assertThatThrownBy(() -> service.printPdcChequePdf(TENANT_ID, COMPANY_ID, 502L, 10L, true, null, "admin"))
                .isInstanceOf(ValidationException.class);

        byte[] preview = service.generatePreviewPdf(
                TENANT_ID, COMPANY_ID, 10L, "Test Vendor", new BigDecimal("100000.00"), LocalDate.of(2026, 8, 20), true);
        assertThat(new String(preview, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
    }
}
