package com.erp.business.finance.application.loan;

import com.erp.business.finance.application.loan.dto.LoanStatementLineResponse;
import com.erp.business.finance.application.loan.dto.LoanStatementResponse;
import com.erp.business.finance.application.loan.dto.LoansReportRowResponse;
import com.erp.business.finance.application.loan.dto.LoansSummaryReportResponse;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;

@Service
public class LoanExportService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public byte[] exportLoanStatementExcel(LoanStatementResponse statement) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Loan Statement");
            CellStyle titleStyle = createTitleStyle(wb);
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle numStyle = createNumberStyle(wb);
            CellStyle boldNumStyle = createBoldNumberStyle(wb);

            int rowIdx = 0;
            Row titleRow = sheet.createRow(rowIdx++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue("Loan Statement: " + statement.loanNumber() + " - " + statement.lenderName());
            titleCell.setCellStyle(titleStyle);

            Row periodRow = sheet.createRow(rowIdx++);
            periodRow.createCell(0).setCellValue("Period: " + fmt(statement.fromDate()) + " to " + fmt(statement.toDate())
                    + (statement.fiscalYearCode() != null ? " (FY " + statement.fiscalYearCode() + ")" : ""));

            Row openRow = sheet.createRow(rowIdx++);
            openRow.createCell(0).setCellValue("Opening Balance");
            setNumCell(openRow, 1, statement.openingBalance(), boldNumStyle);
            rowIdx++;

            String[] cols = {
                    "Date", "Reference", "Type", "Description",
                    "Received", "Principal Repaid", "Interest", "Penal", "TDS", "Net Paid", "Running Balance"
            };
            Row header = sheet.createRow(rowIdx++);
            for (int i = 0; i < cols.length; i++) {
                Cell c = header.createCell(i);
                c.setCellValue(cols[i]);
                c.setCellStyle(headerStyle);
            }

            if (statement.lines() != null) {
                for (LoanStatementLineResponse l : statement.lines()) {
                    Row r = sheet.createRow(rowIdx++);
                    r.createCell(0).setCellValue(fmt(l.date()));
                    r.createCell(1).setCellValue(safe(l.reference()));
                    r.createCell(2).setCellValue(safe(l.entryType()));
                    r.createCell(3).setCellValue(safe(l.description()));
                    setNumCell(r, 4, l.receivedAmount(), numStyle);
                    setNumCell(r, 5, l.principalRepaid(), numStyle);
                    setNumCell(r, 6, l.interestAmount(), numStyle);
                    setNumCell(r, 7, l.penalCharges(), numStyle);
                    setNumCell(r, 8, l.tdsAmount(), numStyle);
                    setNumCell(r, 9, l.netPaid(), numStyle);
                    setNumCell(r, 10, l.runningBalance(), numStyle);
                }
            }

            Row totalRow = sheet.createRow(rowIdx);
            Cell totalLabel = totalRow.createCell(0);
            totalLabel.setCellValue("Closing Totals");
            totalLabel.setCellStyle(boldNumStyle);
            setNumCell(totalRow, 4, statement.totalReceived(), boldNumStyle);
            setNumCell(totalRow, 5, statement.totalPrincipalRepaid(), boldNumStyle);
            setNumCell(totalRow, 6, statement.totalInterest(), boldNumStyle);
            setNumCell(totalRow, 8, statement.totalTds(), boldNumStyle);
            setNumCell(totalRow, 10, statement.closingBalance(), boldNumStyle);

            for (int i = 0; i < cols.length; i++) {
                sheet.autoSizeColumn(i);
            }

            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new RuntimeException("Failed to export loan statement Excel: " + ex.getMessage(), ex);
        }
    }

    public byte[] exportLoansSummaryExcel(LoansSummaryReportResponse report) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Loans Summary");
            CellStyle titleStyle = createTitleStyle(wb);
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle numStyle = createNumberStyle(wb);
            CellStyle boldNumStyle = createBoldNumberStyle(wb);

            int rowIdx = 0;
            Row titleRow = sheet.createRow(rowIdx++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue("Loans & Borrowings Summary Report (Short-Term vs Long-Term Split)");
            titleCell.setCellStyle(titleStyle);

            Row periodRow = sheet.createRow(rowIdx++);
            periodRow.createCell(0).setCellValue("Period: " + fmt(report.fromDate()) + " to " + fmt(report.toDate())
                    + (report.fiscalYearCode() != null ? " (FY " + report.fiscalYearCode() + ")" : ""));
            rowIdx++;

            String[] cols = {
                    "Loan #", "Lender Type", "Lender Name", "Loan Type", "Status", "Rate %",
                    "Opening", "Received", "Principal Repaid", "Interest", "TDS",
                    "Closing Balance", "Short-Term (<12m / OD)", "Long-Term (>12m)"
            };
            Row header = sheet.createRow(rowIdx++);
            for (int i = 0; i < cols.length; i++) {
                Cell c = header.createCell(i);
                c.setCellValue(cols[i]);
                c.setCellStyle(headerStyle);
            }

            if (report.rows() != null) {
                for (LoansReportRowResponse r : report.rows()) {
                    Row row = sheet.createRow(rowIdx++);
                    row.createCell(0).setCellValue(safe(r.loanNumber()));
                    row.createCell(1).setCellValue(r.lenderType() != null ? r.lenderType().name() : "");
                    row.createCell(2).setCellValue(safe(r.lenderName()));
                    row.createCell(3).setCellValue(r.loanType() != null ? r.loanType().name() : "");
                    row.createCell(4).setCellValue(r.status() != null ? r.status().name() : "");
                    setNumCell(row, 5, r.annualInterestRate(), numStyle);
                    setNumCell(row, 6, r.openingBalance(), numStyle);
                    setNumCell(row, 7, r.receivedAmount(), numStyle);
                    setNumCell(row, 8, r.principalRepaid(), numStyle);
                    setNumCell(row, 9, r.interestAmount(), numStyle);
                    setNumCell(row, 10, r.tdsAmount(), numStyle);
                    setNumCell(row, 11, r.closingBalance(), numStyle);
                    setNumCell(row, 12, r.shortTermBalance(), numStyle);
                    setNumCell(row, 13, r.longTermBalance(), numStyle);
                }
            }

            Row totalRow = sheet.createRow(rowIdx);
            Cell totalLabel = totalRow.createCell(0);
            totalLabel.setCellValue("Total");
            totalLabel.setCellStyle(boldNumStyle);
            setNumCell(totalRow, 6, report.totalOpeningBalance(), boldNumStyle);
            setNumCell(totalRow, 7, report.totalReceived(), boldNumStyle);
            setNumCell(totalRow, 8, report.totalPrincipalRepaid(), boldNumStyle);
            setNumCell(totalRow, 9, report.totalInterest(), boldNumStyle);
            setNumCell(totalRow, 10, report.totalTds(), boldNumStyle);
            setNumCell(totalRow, 11, report.totalClosingBalance(), boldNumStyle);
            setNumCell(totalRow, 12, report.totalShortTerm(), boldNumStyle);
            setNumCell(totalRow, 13, report.totalLongTerm(), boldNumStyle);

            for (int i = 0; i < cols.length; i++) {
                sheet.autoSizeColumn(i);
            }

            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new RuntimeException("Failed to export loans summary Excel: " + ex.getMessage(), ex);
        }
    }

    private static CellStyle createTitleStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        Font font = wb.createFont();
        font.setBold(true);
        font.setFontHeightInPoints((short) 12);
        style.setFont(font);
        return style;
    }

    private static CellStyle createHeaderStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        Font font = wb.createFont();
        font.setBold(true);
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private static CellStyle createNumberStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        DataFormat fmt = wb.createDataFormat();
        style.setDataFormat(fmt.getFormat("#,##0.00"));
        return style;
    }

    private static CellStyle createBoldNumberStyle(Workbook wb) {
        CellStyle style = createNumberStyle(wb);
        Font font = wb.createFont();
        font.setBold(true);
        style.setFont(font);
        return style;
    }

    private static void setNumCell(Row row, int col, BigDecimal val, CellStyle style) {
        Cell c = row.createCell(col);
        c.setCellValue(val != null ? val.doubleValue() : 0.0);
        c.setCellStyle(style);
    }

    private static String fmt(java.time.LocalDate d) {
        return d != null ? d.format(DATE_FMT) : "";
    }

    private static String safe(String s) {
        return s != null ? s : "";
    }
}
