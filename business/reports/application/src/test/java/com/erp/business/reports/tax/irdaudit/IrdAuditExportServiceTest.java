package com.erp.business.reports.tax.irdaudit;

import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.Annexure13Response;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.Annexure13Row;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.BalanceConfirmationResponse;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.OneLakhPartiesResponse;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.OneLakhPartyRow;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.WalkInPosSummary;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class IrdAuditExportServiceTest {

    private final IrdAuditExportService exportService = new IrdAuditExportService();

    @Test
    void exportOneLakhPartiesExcel_producesValidWorkbookWithTotals() throws Exception {
        OneLakhPartiesResponse response = new OneLakhPartiesResponse(
                "Kodbiz Trading Pvt Ltd",
                "Kodbiz Trading Private Limited",
                "609988776",
                "Kathmandu",
                3L,
                "2082/83",
                LocalDate.of(2025, 7, 17),
                LocalDate.of(2026, 7, 16),
                "2082-04-01",
                "2083-03-31",
                new BigDecimal("100000.00"),
                "ALL",
                0,
                List.of(new OneLakhPartyRow(
                        "PAN:301234567",
                        "CUSTOMER",
                        101L,
                        null,
                        "Everest Traders",
                        "C-101",
                        "301234567",
                        false,
                        "Kathmandu",
                        "9800000000",
                        "info@everest.com",
                        new BigDecimal("150000.00"),
                        new BigDecimal("19500.00"),
                        new BigDecimal("169500.00"),
                        new BigDecimal("100000.00"),
                        new BigDecimal("69500.00"),
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        new BigDecimal("150000.00"),
                        new BigDecimal("169500.00")
                )),
                new BigDecimal("150000.00"),
                new BigDecimal("169500.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("150000.00"),
                1
        );

        byte[] bytes = exportService.exportOneLakhPartiesExcel(response);
        assertThat(bytes).isNotEmpty();

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            XSSFSheet sheet = wb.getSheet("One Lakh Above");
            assertThat(sheet).isNotNull();
            assertThat(sheet.getRow(4).getCell(0).getStringCellValue()).isEqualTo("S.N.");
            assertThat(sheet.getRow(5).getCell(2).getStringCellValue()).isEqualTo("Everest Traders");
            assertThat(sheet.getRow(6).getCell(1).getStringCellValue()).isEqualTo("TOTAL");
            assertThat(sheet.getRow(6).getCell(8).getNumericCellValue()).isEqualTo(150000.00);
        }
    }

    @Test
    void exportAnnexure13ExcelAndCsv_producesValidWorkbookAndUtf8BomCsv() throws Exception {
        Annexure13Response response = new Annexure13Response(
                "Kodbiz Trading Pvt Ltd",
                "Kodbiz Trading Private Limited",
                "609988776",
                "Kathmandu",
                3L,
                "2082/83",
                LocalDate.of(2025, 7, 17),
                LocalDate.of(2026, 7, 16),
                "2082-04-01",
                "2083-03-31",
                0,
                List.of(new Annexure13Row(
                        1,
                        "PAN:301234567",
                        "BOTH",
                        101L,
                        201L,
                        "Himalayan Enterprises",
                        "301234567",
                        false,
                        new BigDecimal("20000.00"),
                        "DR",
                        new BigDecimal("100000.00"),
                        new BigDecimal("13000.00"),
                        new BigDecimal("113000.00"),
                        new BigDecimal("50000.00"),
                        new BigDecimal("63000.00"),
                        new BigDecimal("60000.00"),
                        new BigDecimal("7800.00"),
                        new BigDecimal("67800.00"),
                        new BigDecimal("40000.00"),
                        new BigDecimal("27800.00"),
                        new BigDecimal("35000.00"),
                        "DR"
                )),
                new WalkInPosSummary(
                        3,
                        new BigDecimal("25000.00"),
                        new BigDecimal("3250.00"),
                        new BigDecimal("28250.00"),
                        new BigDecimal("28250.00"),
                        BigDecimal.ZERO
                ),
                new BigDecimal("20000.00"),
                new BigDecimal("100000.00"),
                new BigDecimal("13000.00"),
                new BigDecimal("113000.00"),
                new BigDecimal("60000.00"),
                new BigDecimal("7800.00"),
                new BigDecimal("67800.00"),
                new BigDecimal("35000.00"),
                1
        );

        byte[] xlsx = exportService.exportAnnexure13Excel(response);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            XSSFSheet sheet = wb.getSheet("Annexure 13");
            assertThat(sheet).isNotNull();
            assertThat(sheet.getRow(5).getCell(2).getStringCellValue()).isEqualTo("Himalayan Enterprises");
            assertThat(sheet.getRow(8).getCell(1).getStringCellValue()).isEqualTo("POS_WALKIN");
        }

        byte[] csvBytes = exportService.exportAnnexure13Csv(response);
        String csv = new String(csvBytes, StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFFS.N.,Party Type,Party Name");
        assertThat(csv).contains("Himalayan Enterprises");
        assertThat(csv).contains("POS_WALKIN");
    }

    @Test
    void exportBalanceConfirmationPdf_producesValidPdfBytesForSingleAndBulk() {
        BalanceConfirmationResponse letter = new BalanceConfirmationResponse(
                "Kodbiz Trading Pvt Ltd",
                "Kodbiz Trading Private Limited",
                "609988776",
                "Kathmandu",
                "01-5550000",
                "accounts@kodbiz.com",
                3L,
                "2082/83",
                LocalDate.of(2025, 7, 17),
                LocalDate.of(2026, 7, 16),
                "2082-04-01",
                "2083-03-31",
                LocalDate.of(2026, 7, 16),
                "2083-03-31",
                "CUSTOMER",
                101L,
                "C-101",
                "Everest Distributors",
                "600112233",
                false,
                "Pokhara",
                "9800000000",
                "everest@example.com",
                new BigDecimal("20000.00"),
                "DR",
                new BigDecimal("113000.00"),
                new BigDecimal("60000.00"),
                new BigDecimal("73000.00"),
                "DR",
                2,
                new BigDecimal("113000.00"),
                BigDecimal.ZERO,
                new BigDecimal("60000.00"),
                new BigDecimal("53000.00")
        );

        byte[] singlePdf = exportService.exportBalanceConfirmationPdf(List.of(letter));
        assertThat(new String(singlePdf, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");

        byte[] bulkPdf = exportService.exportBalanceConfirmationPdf(List.of(letter, letter));
        assertThat(new String(bulkPdf, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
        assertThat(bulkPdf.length).isGreaterThan(singlePdf.length);
    }
}
