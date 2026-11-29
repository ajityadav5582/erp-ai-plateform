package com.erp.business.reports.export;

import com.erp.business.reports.vat.annex10.VatReturnResponse;
import com.erp.business.reports.vat.annex5.Annex5SalesBookResponse;
import com.erp.business.reports.vat.annex7.Annex7DebitNoteResponse;
import com.erp.business.reports.vat.annex8.Annex8PurchaseBookResponse;
import com.erp.business.reports.vat.annex9.Annex9CreditNoteResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VatReportExportServiceTest {

    private VatReportExportServiceImpl exportService;

    @BeforeEach
    void setUp() {
        exportService = new VatReportExportServiceImpl();
    }

    @Test
    @DisplayName("Annex 5 Excel and PDF export should produce non-empty valid byte arrays")
    void testAnnex5Export() {
        Annex5SalesBookResponse.SalesBookRow row = new Annex5SalesBookResponse.SalesBookRow(
                1L, "INV-001", LocalDate.now(), "2081-08-10", "Test Customer", "123456789",
                new BigDecimal("1000.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("130.00"),
                new BigDecimal("1130.00"), "WHOLESALE", "ACTIVE", 1L
        );
        Annex5SalesBookResponse data = new Annex5SalesBookResponse(
                "Acme Nepal Pvt Ltd", "123456789", "FY-2081/82", 8, "Mangsir",
                "2081-08-01", "2081-08-30", List.of(row),
                new BigDecimal("1000.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("130.00"),
                new BigDecimal("1130.00"), 1
        );

        byte[] excelBytes = exportService.exportAnnex5Excel(data);
        assertNotNull(excelBytes);
        assertTrue(excelBytes.length > 0);

        byte[] pdfBytes = exportService.exportAnnex5Pdf(data);
        assertNotNull(pdfBytes);
        assertTrue(pdfBytes.length > 0);
        // Verify PDF Magic header %PDF
        assertEquals('%', (char) pdfBytes[0]);
        assertEquals('P', (char) pdfBytes[1]);
        assertEquals('D', (char) pdfBytes[2]);
        assertEquals('F', (char) pdfBytes[3]);
    }

    @Test
    @DisplayName("Annex 8 Excel and PDF export should produce non-empty valid byte arrays")
    void testAnnex8Export() {
        Annex8PurchaseBookResponse.PurchaseBookRow row = new Annex8PurchaseBookResponse.PurchaseBookRow(
                1L, "PINV-001", LocalDate.now(), "2081-08-10", "Test Supplier", "987654321",
                new BigDecimal("2000.00"), BigDecimal.ZERO, new BigDecimal("260.00"),
                new BigDecimal("2260.00"), "ACTIVE", 1L
        );
        Annex8PurchaseBookResponse data = new Annex8PurchaseBookResponse(
                "Acme Nepal Pvt Ltd", "123456789", "FY-2081/82", 8, "Mangsir",
                "2081-08-01", "2081-08-30", List.of(row),
                new BigDecimal("2000.00"), BigDecimal.ZERO, new BigDecimal("260.00"),
                new BigDecimal("2260.00"), 1
        );

        byte[] excelBytes = exportService.exportAnnex8Excel(data);
        assertNotNull(excelBytes);
        assertTrue(excelBytes.length > 0);

        byte[] pdfBytes = exportService.exportAnnex8Pdf(data);
        assertNotNull(pdfBytes);
        assertTrue(pdfBytes.length > 0);
    }

    @Test
    @DisplayName("Annex 10 Excel and PDF export should produce non-empty valid byte arrays")
    void testAnnex10Export() {
        VatReturnResponse data = new VatReturnResponse(
                1L, 1L, 8,
                new BigDecimal("10000.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10000.00"),
                new BigDecimal("1300.00"), BigDecimal.ZERO, new BigDecimal("1300.00"),
                new BigDecimal("6000.00"), BigDecimal.ZERO, new BigDecimal("6000.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("780.00"), BigDecimal.ZERO, new BigDecimal("780.00"),
                BigDecimal.ZERO, new BigDecimal("520.00"), BigDecimal.ZERO
        );

        byte[] excelBytes = exportService.exportAnnex10Excel(data, "Acme Nepal", "123456789", "2081/82");
        assertNotNull(excelBytes);
        assertTrue(excelBytes.length > 0);

        byte[] pdfBytes = exportService.exportAnnex10Pdf(data, "Acme Nepal", "123456789", "2081/82");
        assertNotNull(pdfBytes);
        assertTrue(pdfBytes.length > 0);
        assertEquals('%', (char) pdfBytes[0]);
    }
}

