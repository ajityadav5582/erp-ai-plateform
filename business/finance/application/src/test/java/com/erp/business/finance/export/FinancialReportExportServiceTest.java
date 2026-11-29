package com.erp.business.finance.export;

import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.dto.BalanceSheetResponse;
import com.erp.business.finance.dto.ProfitLossResponse;
import com.erp.business.finance.dto.TrialBalanceLineResponse;
import com.erp.business.finance.dto.TrialBalanceResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FinancialReportExportServiceTest {

    private FinancialReportExportServiceImpl exportService;

    @BeforeEach
    void setUp() {
        exportService = new FinancialReportExportServiceImpl();
    }

    @Test
    @DisplayName("Trial Balance Excel and PDF export should produce non-empty valid byte arrays")
    void testTrialBalanceExport() {
        TrialBalanceLineResponse line1 = new TrialBalanceLineResponse(
                1L, "1010", "Cash in Hand", "Current Assets", AccountRootType.ASSET,
                new BigDecimal("50000.00"), BigDecimal.ZERO
        );
        TrialBalanceLineResponse line2 = new TrialBalanceLineResponse(
                2L, "3010", "Share Capital", "Equity", AccountRootType.EQUITY,
                BigDecimal.ZERO, new BigDecimal("50000.00")
        );
        TrialBalanceResponse data = new TrialBalanceResponse(
                1L, LocalDate.now(), "2081-08-10",
                new BigDecimal("50000.00"), new BigDecimal("50000.00"), true,
                List.of(line1, line2)
        );

        byte[] excelBytes = exportService.exportTrialBalanceExcel(data, "Acme Corp", "123456789");
        assertNotNull(excelBytes);
        assertTrue(excelBytes.length > 0);

        byte[] pdfBytes = exportService.exportTrialBalancePdf(data, "Acme Corp", "123456789");
        assertNotNull(pdfBytes);
        assertTrue(pdfBytes.length > 0);
        assertEquals('%', (char) pdfBytes[0]);
    }

    @Test
    @DisplayName("Profit & Loss Excel and PDF export should produce non-empty valid byte arrays")
    void testProfitLossExport() {
        ProfitLossResponse.FinancialReportAccountLine rev = new ProfitLossResponse.FinancialReportAccountLine(
                10L, "4010", "Sales Revenue", "Operating Revenue", new BigDecimal("100000.00")
        );
        ProfitLossResponse.FinancialReportAccountLine exp = new ProfitLossResponse.FinancialReportAccountLine(
                20L, "5010", "Office Rent", "Operating Expenses", new BigDecimal("20000.00")
        );
        ProfitLossResponse data = new ProfitLossResponse(
                1L, LocalDate.of(2024, 7, 16), LocalDate.of(2025, 7, 15),
                new BigDecimal("100000.00"), BigDecimal.ZERO, new BigDecimal("100000.00"),
                new BigDecimal("20000.00"), new BigDecimal("80000.00"), new BigDecimal("80000.00"),
                List.of(rev), List.of(), List.of(exp)
        );

        byte[] excelBytes = exportService.exportProfitLossExcel(data, "Acme Corp", "123456789");
        assertNotNull(excelBytes);
        assertTrue(excelBytes.length > 0);

        byte[] pdfBytes = exportService.exportProfitLossPdf(data, "Acme Corp", "123456789");
        assertNotNull(pdfBytes);
        assertTrue(pdfBytes.length > 0);
        assertEquals('%', (char) pdfBytes[0]);
    }

    @Test
    @DisplayName("Balance Sheet Excel and PDF export should produce non-empty valid byte arrays")
    void testBalanceSheetExport() {
        BalanceSheetResponse.BalanceSheetAccountLine assetLine = new BalanceSheetResponse.BalanceSheetAccountLine(
                1L, "1010", "Cash in Hand", new BigDecimal("50000.00")
        );
        BalanceSheetResponse.BalanceSheetGroupSection assetSec = new BalanceSheetResponse.BalanceSheetGroupSection(
                "Current Assets", new BigDecimal("50000.00"), List.of(assetLine)
        );

        BalanceSheetResponse.BalanceSheetAccountLine eqLine = new BalanceSheetResponse.BalanceSheetAccountLine(
                2L, "3010", "Share Capital", new BigDecimal("50000.00")
        );
        BalanceSheetResponse.BalanceSheetGroupSection eqSec = new BalanceSheetResponse.BalanceSheetGroupSection(
                "Share Capital", new BigDecimal("50000.00"), List.of(eqLine)
        );

        BalanceSheetResponse data = new BalanceSheetResponse(
                1L, LocalDate.now(), "2081-08-10",
                new BigDecimal("50000.00"), BigDecimal.ZERO, new BigDecimal("50000.00"), new BigDecimal("50000.00"),
                true, List.of(assetSec), List.of(), List.of(eqSec)
        );

        byte[] excelBytes = exportService.exportBalanceSheetExcel(data, "Acme Corp", "123456789");
        assertNotNull(excelBytes);
        assertTrue(excelBytes.length > 0);

        byte[] pdfBytes = exportService.exportBalanceSheetPdf(data, "Acme Corp", "123456789");
        assertNotNull(pdfBytes);
        assertTrue(pdfBytes.length > 0);
        assertEquals('%', (char) pdfBytes[0]);
    }
}

