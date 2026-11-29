package com.erp.business.finance.export;

import com.erp.business.finance.dto.BalanceSheetResponse;
import com.erp.business.finance.dto.ProfitLossResponse;
import com.erp.business.finance.dto.TrialBalanceLineResponse;
import com.erp.business.finance.dto.TrialBalanceResponse;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;

@Slf4j
@Service
public class FinancialReportExportServiceImpl implements FinancialReportExportService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    // =========================================================================
    // TRIAL BALANCE
    // =========================================================================

    @Override
    public byte[] exportTrialBalanceExcel(TrialBalanceResponse data, String companyName, String companyPan) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Trial Balance");
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle numStyle = createNumberStyle(wb);
            CellStyle boldNumStyle = createBoldNumberStyle(wb);

            int rowIdx = createTitleBanner(sheet, wb, "Trial Balance (सन्तुलन परीक्षण)",
                    companyName, companyPan, "As of Date: " + (data.asOfDate() != null ? data.asOfDate().format(DATE_FMT) : "")
                            + (data.asOfDateNp() != null ? " (" + data.asOfDateNp() + ")" : ""));

            Row header = sheet.createRow(rowIdx++);
            String[] cols = {"Code", "Account Name", "Group", "Type", "Debit (NPR)", "Credit (NPR)"};
            for (int i = 0; i < cols.length; i++) {
                Cell c = header.createCell(i);
                c.setCellValue(cols[i]);
                c.setCellStyle(headerStyle);
            }

            if (data.lines() != null) {
                for (TrialBalanceLineResponse r : data.lines()) {
                    Row row = sheet.createRow(rowIdx++);
                    row.createCell(0).setCellValue(r.accountCode() != null ? r.accountCode() : "");
                    row.createCell(1).setCellValue(r.accountName() != null ? r.accountName() : "");
                    row.createCell(2).setCellValue(r.accountGroupName() != null ? r.accountGroupName() : "");
                    row.createCell(3).setCellValue(r.rootType() != null ? r.rootType().name() : "");
                    setNumCell(row, 4, r.debitAmount(), numStyle);
                    setNumCell(row, 5, r.creditAmount(), numStyle);
                }
            }

            // Totals Row
            Row totalRow = sheet.createRow(rowIdx);
            Cell totalLabel = totalRow.createCell(0);
            totalLabel.setCellValue("Total");
            totalLabel.setCellStyle(boldNumStyle);

            setNumCell(totalRow, 4, data.totalDebit(), boldNumStyle);
            setNumCell(totalRow, 5, data.totalCredit(), boldNumStyle);

            for (int i = 0; i < cols.length; i++) {
                sheet.autoSizeColumn(i);
            }

            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate Trial Balance Excel", ex);
            throw new RuntimeException("Excel export failed: " + ex.getMessage(), ex);
        }
    }

    @Override
    public byte[] exportTrialBalancePdf(TrialBalanceResponse data, String companyName, String companyPan) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 20, 20, 25, 25);
            PdfWriter.getInstance(doc, out);
            doc.open();

            addPdfHeader(doc, "Trial Balance (सन्तुलन परीक्षण)", companyName, companyPan,
                    "As of Date: " + (data.asOfDate() != null ? data.asOfDate().format(DATE_FMT) : "")
                            + (data.asOfDateNp() != null ? " (" + data.asOfDateNp() + ")" : ""));

            PdfPTable table = new PdfPTable(new float[]{2f, 5f, 3f, 2f, 3f, 3f});
            table.setWidthPercentage(100);
            table.setHeaderRows(1);

            String[] headers = {"Code", "Account Name", "Group", "Type", "Debit (NPR)", "Credit (NPR)"};
            for (String h : headers) {
                table.addCell(createPdfHeaderCell(h));
            }

            if (data.lines() != null) {
                for (TrialBalanceLineResponse r : data.lines()) {
                    table.addCell(createPdfCell(r.accountCode(), Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(r.accountName(), Element.ALIGN_LEFT));
                    table.addCell(createPdfCell(r.accountGroupName(), Element.ALIGN_LEFT));
                    table.addCell(createPdfCell(r.rootType() != null ? r.rootType().name() : "", Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(formatMoney(r.debitAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(formatMoney(r.creditAmount()), Element.ALIGN_RIGHT));
                }
            }

            PdfPCell totalCell = new PdfPCell(new Phrase("Total", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f)));
            totalCell.setColspan(4);
            totalCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            table.addCell(totalCell);
            table.addCell(createPdfBoldCell(formatMoney(data.totalDebit()), Element.ALIGN_RIGHT));
            table.addCell(createPdfBoldCell(formatMoney(data.totalCredit()), Element.ALIGN_RIGHT));

            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate Trial Balance PDF", ex);
            throw new RuntimeException("PDF export failed: " + ex.getMessage(), ex);
        }
    }

    // =========================================================================
    // PROFIT AND LOSS (P&L)
    // =========================================================================

    @Override
    public byte[] exportProfitLossExcel(ProfitLossResponse data, String companyName, String companyPan) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Profit and Loss");
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle numStyle = createNumberStyle(wb);
            CellStyle boldNumStyle = createBoldNumberStyle(wb);
            CellStyle sectionHeaderStyle = createSectionHeaderStyle(wb);

            String period = "From: " + (data.fromDate() != null ? data.fromDate().format(DATE_FMT) : "")
                    + "  To: " + (data.toDate() != null ? data.toDate().format(DATE_FMT) : "");
            int rowIdx = createTitleBanner(sheet, wb, "Statement of Profit and Loss (नाफा नोक्सान हिसाब)",
                    companyName, companyPan, period);

            Row hRow = sheet.createRow(rowIdx++);
            Cell c1 = hRow.createCell(0); c1.setCellValue("Account / Particulars"); c1.setCellStyle(headerStyle);
            Cell c2 = hRow.createCell(1); c2.setCellValue("Amount (NPR)"); c2.setCellStyle(headerStyle);

            // 1. Revenue
            rowIdx = addSectionRow(sheet, rowIdx++, "1. Operating Revenue (बिक्री आम्दानी)", sectionHeaderStyle);
            if (data.revenueLines() != null) {
                for (ProfitLossResponse.FinancialReportAccountLine l : data.revenueLines()) {
                    rowIdx = addDataRow(sheet, rowIdx++, "   " + l.accountCode() + " - " + l.accountName(), l.amount(), numStyle);
                }
            }
            rowIdx = addDataRow(sheet, rowIdx++, "Total Revenue (A)", data.totalRevenue(), boldNumStyle);

            // 2. Cost of Goods Sold
            rowIdx = addSectionRow(sheet, rowIdx++, "2. Cost of Goods Sold (बिक्री भएको मालसामानको लागत)", sectionHeaderStyle);
            if (data.cogsLines() != null) {
                for (ProfitLossResponse.FinancialReportAccountLine l : data.cogsLines()) {
                    rowIdx = addDataRow(sheet, rowIdx++, "   " + l.accountCode() + " - " + l.accountName(), l.amount(), numStyle);
                }
            }
            rowIdx = addDataRow(sheet, rowIdx++, "Total COGS (B)", data.totalCogs(), boldNumStyle);

            // Gross Profit
            rowIdx = addDataRow(sheet, rowIdx++, "Gross Profit (A - B)", data.grossProfit(), boldNumStyle);

            // 3. Operating Expenses
            rowIdx = addSectionRow(sheet, rowIdx++, "3. Operating Expenses (सञ्चालन खर्च)", sectionHeaderStyle);
            if (data.expenseLines() != null) {
                for (ProfitLossResponse.FinancialReportAccountLine l : data.expenseLines()) {
                    rowIdx = addDataRow(sheet, rowIdx++, "   " + l.accountCode() + " - " + l.accountName(), l.amount(), numStyle);
                }
            }
            rowIdx = addDataRow(sheet, rowIdx++, "Total Operating Expenses (C)", data.totalOperatingExpenses(), boldNumStyle);

            // Net Profit
            rowIdx = addDataRow(sheet, rowIdx++, "Net Operating Income", data.netOperatingIncome(), boldNumStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Net Profit / (Loss) for the Period", data.netProfitOrLoss(), boldNumStyle);

            sheet.setColumnWidth(0, 50 * 256);
            sheet.setColumnWidth(1, 20 * 256);

            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate P&L Excel", ex);
            throw new RuntimeException("Excel export failed: " + ex.getMessage(), ex);
        }
    }

    @Override
    public byte[] exportProfitLossPdf(ProfitLossResponse data, String companyName, String companyPan) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 25, 25, 25, 25);
            PdfWriter.getInstance(doc, out);
            doc.open();

            String period = "From: " + (data.fromDate() != null ? data.fromDate().format(DATE_FMT) : "")
                    + "  To: " + (data.toDate() != null ? data.toDate().format(DATE_FMT) : "");
            addPdfHeader(doc, "Statement of Profit and Loss (नाफा नोक्सान हिसाब)", companyName, companyPan, period);

            PdfPTable table = new PdfPTable(new float[]{7f, 3f});
            table.setWidthPercentage(100);

            // 1. Revenue
            addPdfSectionHeader(table, "1. Operating Revenue (बिक्री आम्दानी)");
            if (data.revenueLines() != null) {
                for (ProfitLossResponse.FinancialReportAccountLine l : data.revenueLines()) {
                    addPdfRow(table, "   " + l.accountCode() + " - " + l.accountName(), formatMoney(l.amount()), false);
                }
            }
            addPdfRow(table, "Total Revenue (A)", formatMoney(data.totalRevenue()), true);

            // 2. COGS
            addPdfSectionHeader(table, "2. Cost of Goods Sold (बिक्री भएको मालसामानको लागत)");
            if (data.cogsLines() != null) {
                for (ProfitLossResponse.FinancialReportAccountLine l : data.cogsLines()) {
                    addPdfRow(table, "   " + l.accountCode() + " - " + l.accountName(), formatMoney(l.amount()), false);
                }
            }
            addPdfRow(table, "Total COGS (B)", formatMoney(data.totalCogs()), true);

            addPdfRow(table, "Gross Profit (A - B)", formatMoney(data.grossProfit()), true);

            // 3. Operating Expenses
            addPdfSectionHeader(table, "3. Operating Expenses (सञ्चालन खर्च)");
            if (data.expenseLines() != null) {
                for (ProfitLossResponse.FinancialReportAccountLine l : data.expenseLines()) {
                    addPdfRow(table, "   " + l.accountCode() + " - " + l.accountName(), formatMoney(l.amount()), false);
                }
            }
            addPdfRow(table, "Total Operating Expenses (C)", formatMoney(data.totalOperatingExpenses()), true);

            addPdfRow(table, "Net Operating Income", formatMoney(data.netOperatingIncome()), true);
            addPdfRow(table, "Net Profit / (Loss) for the Period", formatMoney(data.netProfitOrLoss()), true);

            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate P&L PDF", ex);
            throw new RuntimeException("PDF export failed: " + ex.getMessage(), ex);
        }
    }

    // =========================================================================
    // BALANCE SHEET
    // =========================================================================

    @Override
    public byte[] exportBalanceSheetExcel(BalanceSheetResponse data, String companyName, String companyPan) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Balance Sheet");
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle numStyle = createNumberStyle(wb);
            CellStyle boldNumStyle = createBoldNumberStyle(wb);
            CellStyle sectionHeaderStyle = createSectionHeaderStyle(wb);

            int rowIdx = createTitleBanner(sheet, wb, "Balance Sheet / Statement of Financial Position (वासलात)",
                    companyName, companyPan, "As of Date: " + (data.asOfDate() != null ? data.asOfDate().format(DATE_FMT) : "")
                            + (data.asOfDateNp() != null ? " (" + data.asOfDateNp() + ")" : ""));

            Row hRow = sheet.createRow(rowIdx++);
            Cell c1 = hRow.createCell(0); c1.setCellValue("Assets / Liabilities & Equity"); c1.setCellStyle(headerStyle);
            Cell c2 = hRow.createCell(1); c2.setCellValue("Amount (NPR)"); c2.setCellStyle(headerStyle);

            // ASSETS
            rowIdx = addSectionRow(sheet, rowIdx++, "ASSETS (सम्पत्ति)", sectionHeaderStyle);
            if (data.assetSections() != null) {
                for (BalanceSheetResponse.BalanceSheetGroupSection s : data.assetSections()) {
                    rowIdx = addSectionRow(sheet, rowIdx++, "   " + s.groupName(), sectionHeaderStyle);
                    if (s.accounts() != null) {
                        for (BalanceSheetResponse.BalanceSheetAccountLine acc : s.accounts()) {
                            rowIdx = addDataRow(sheet, rowIdx++, "      " + acc.accountCode() + " - " + acc.accountName(), acc.balance(), numStyle);
                        }
                    }
                    rowIdx = addDataRow(sheet, rowIdx++, "   Total " + s.groupName(), s.groupTotal(), boldNumStyle);
                }
            }
            rowIdx = addDataRow(sheet, rowIdx++, "TOTAL ASSETS", data.totalAssets(), boldNumStyle);

            // LIABILITIES
            rowIdx = addSectionRow(sheet, rowIdx++, "LIABILITIES (दायित्व)", sectionHeaderStyle);
            if (data.liabilitySections() != null) {
                for (BalanceSheetResponse.BalanceSheetGroupSection s : data.liabilitySections()) {
                    rowIdx = addSectionRow(sheet, rowIdx++, "   " + s.groupName(), sectionHeaderStyle);
                    if (s.accounts() != null) {
                        for (BalanceSheetResponse.BalanceSheetAccountLine acc : s.accounts()) {
                            rowIdx = addDataRow(sheet, rowIdx++, "      " + acc.accountCode() + " - " + acc.accountName(), acc.balance(), numStyle);
                        }
                    }
                    rowIdx = addDataRow(sheet, rowIdx++, "   Total " + s.groupName(), s.groupTotal(), boldNumStyle);
                }
            }
            rowIdx = addDataRow(sheet, rowIdx++, "TOTAL LIABILITIES", data.totalLiabilities(), boldNumStyle);

            // EQUITY
            rowIdx = addSectionRow(sheet, rowIdx++, "EQUITY (पूँजी तथा कोष)", sectionHeaderStyle);
            if (data.equitySections() != null) {
                for (BalanceSheetResponse.BalanceSheetGroupSection s : data.equitySections()) {
                    rowIdx = addSectionRow(sheet, rowIdx++, "   " + s.groupName(), sectionHeaderStyle);
                    if (s.accounts() != null) {
                        for (BalanceSheetResponse.BalanceSheetAccountLine acc : s.accounts()) {
                            rowIdx = addDataRow(sheet, rowIdx++, "      " + acc.accountCode() + " - " + acc.accountName(), acc.balance(), numStyle);
                        }
                    }
                    rowIdx = addDataRow(sheet, rowIdx++, "   Total " + s.groupName(), s.groupTotal(), boldNumStyle);
                }
            }
            rowIdx = addDataRow(sheet, rowIdx++, "TOTAL EQUITY", data.totalEquity(), boldNumStyle);

            rowIdx = addDataRow(sheet, rowIdx++, "TOTAL LIABILITIES & EQUITY", data.totalLiabilitiesAndEquity(), boldNumStyle);

            sheet.setColumnWidth(0, 50 * 256);
            sheet.setColumnWidth(1, 20 * 256);

            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate Balance Sheet Excel", ex);
            throw new RuntimeException("Excel export failed: " + ex.getMessage(), ex);
        }
    }

    @Override
    public byte[] exportBalanceSheetPdf(BalanceSheetResponse data, String companyName, String companyPan) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 25, 25, 25, 25);
            PdfWriter.getInstance(doc, out);
            doc.open();

            addPdfHeader(doc, "Balance Sheet (वासलात)", companyName, companyPan,
                    "As of Date: " + (data.asOfDate() != null ? data.asOfDate().format(DATE_FMT) : "")
                            + (data.asOfDateNp() != null ? " (" + data.asOfDateNp() + ")" : ""));

            PdfPTable table = new PdfPTable(new float[]{7f, 3f});
            table.setWidthPercentage(100);

            // ASSETS
            addPdfSectionHeader(table, "ASSETS (सम्पत्ति)");
            if (data.assetSections() != null) {
                for (BalanceSheetResponse.BalanceSheetGroupSection s : data.assetSections()) {
                    addPdfSubSectionHeader(table, "  " + s.groupName());
                    if (s.accounts() != null) {
                        for (BalanceSheetResponse.BalanceSheetAccountLine acc : s.accounts()) {
                            addPdfRow(table, "    " + acc.accountCode() + " - " + acc.accountName(), formatMoney(acc.balance()), false);
                        }
                    }
                    addPdfRow(table, "  Total " + s.groupName(), formatMoney(s.groupTotal()), true);
                }
            }
            addPdfRow(table, "TOTAL ASSETS", formatMoney(data.totalAssets()), true);

            // LIABILITIES
            addPdfSectionHeader(table, "LIABILITIES (दायित्व)");
            if (data.liabilitySections() != null) {
                for (BalanceSheetResponse.BalanceSheetGroupSection s : data.liabilitySections()) {
                    addPdfSubSectionHeader(table, "  " + s.groupName());
                    if (s.accounts() != null) {
                        for (BalanceSheetResponse.BalanceSheetAccountLine acc : s.accounts()) {
                            addPdfRow(table, "    " + acc.accountCode() + " - " + acc.accountName(), formatMoney(acc.balance()), false);
                        }
                    }
                    addPdfRow(table, "  Total " + s.groupName(), formatMoney(s.groupTotal()), true);
                }
            }
            addPdfRow(table, "TOTAL LIABILITIES", formatMoney(data.totalLiabilities()), true);

            // EQUITY
            addPdfSectionHeader(table, "EQUITY (पूँजी तथा कोष)");
            if (data.equitySections() != null) {
                for (BalanceSheetResponse.BalanceSheetGroupSection s : data.equitySections()) {
                    addPdfSubSectionHeader(table, "  " + s.groupName());
                    if (s.accounts() != null) {
                        for (BalanceSheetResponse.BalanceSheetAccountLine acc : s.accounts()) {
                            addPdfRow(table, "    " + acc.accountCode() + " - " + acc.accountName(), formatMoney(acc.balance()), false);
                        }
                    }
                    addPdfRow(table, "  Total " + s.groupName(), formatMoney(s.groupTotal()), true);
                }
            }
            addPdfRow(table, "TOTAL EQUITY", formatMoney(data.totalEquity()), true);

            addPdfRow(table, "TOTAL LIABILITIES & EQUITY", formatMoney(data.totalLiabilitiesAndEquity()), true);

            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate Balance Sheet PDF", ex);
            throw new RuntimeException("PDF export failed: " + ex.getMessage(), ex);
        }
    }

    // =========================================================================
    // HELPER METHODS
    // =========================================================================

    private int createTitleBanner(Sheet sheet, Workbook wb, String title, String compName, String pan, String subtitle) {
        org.apache.poi.ss.usermodel.Font titleFont = wb.createFont();
        titleFont.setBold(true);
        titleFont.setFontHeightInPoints((short) 14);
        CellStyle titleStyle = wb.createCellStyle();
        titleStyle.setFont(titleFont);

        int rowIdx = 0;
        Row r0 = sheet.createRow(rowIdx++);
        Cell c0 = r0.createCell(0);
        c0.setCellValue(title);
        c0.setCellStyle(titleStyle);

        Row r1 = sheet.createRow(rowIdx++);
        r1.createCell(0).setCellValue("Company: " + (compName != null ? compName : "N/A") + "  |  PAN: " + (pan != null ? pan : "N/A"));

        Row r2 = sheet.createRow(rowIdx++);
        r2.createCell(0).setCellValue(subtitle != null ? subtitle : "");

        rowIdx++;
        return rowIdx;
    }

    private CellStyle createHeaderStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        org.apache.poi.ss.usermodel.Font font = wb.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        return style;
    }

    private CellStyle createSectionHeaderStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        org.apache.poi.ss.usermodel.Font font = wb.createFont();
        font.setBold(true);
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private CellStyle createNumberStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        DataFormat format = wb.createDataFormat();
        style.setDataFormat(format.getFormat("#,##0.00"));
        style.setAlignment(HorizontalAlignment.RIGHT);
        return style;
    }

    private CellStyle createBoldNumberStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        org.apache.poi.ss.usermodel.Font font = wb.createFont();
        font.setBold(true);
        style.setFont(font);
        DataFormat format = wb.createDataFormat();
        style.setDataFormat(format.getFormat("#,##0.00"));
        style.setAlignment(HorizontalAlignment.RIGHT);
        return style;
    }

    private void setNumCell(Row row, int col, BigDecimal val, CellStyle style) {
        Cell c = row.createCell(col);
        if (val != null) {
            c.setCellValue(val.doubleValue());
        } else {
            c.setCellValue(0.00);
        }
        c.setCellStyle(style);
    }

    private int addSectionRow(Sheet sheet, int rowIdx, String title, CellStyle style) {
        Row r = sheet.createRow(rowIdx);
        Cell c = r.createCell(0);
        c.setCellValue(title);
        c.setCellStyle(style);
        return rowIdx + 1;
    }

    private int addDataRow(Sheet sheet, int rowIdx, String label, BigDecimal amount, CellStyle style) {
        Row r = sheet.createRow(rowIdx);
        r.createCell(0).setCellValue(label);
        setNumCell(r, 1, amount, style);
        return rowIdx + 1;
    }

    private void addPdfHeader(Document doc, String title, String compName, String pan, String subtitle) throws DocumentException {
        com.lowagie.text.Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, Color.BLACK);
        Paragraph pTitle = new Paragraph(title, titleFont);
        pTitle.setAlignment(Element.ALIGN_CENTER);
        doc.add(pTitle);

        com.lowagie.text.Font subFont = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.DARK_GRAY);
        String sub = "Company: " + (compName != null ? compName : "N/A") + "  |  PAN: " + (pan != null ? pan : "N/A")
                + "  |  " + (subtitle != null ? subtitle : "");
        Paragraph pSub = new Paragraph(sub, subFont);
        pSub.setAlignment(Element.ALIGN_CENTER);
        pSub.setSpacingAfter(12);
        doc.add(pSub);
    }

    private PdfPCell createPdfHeaderCell(String text) {
        com.lowagie.text.Font font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, Color.WHITE);
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(new Color(41, 128, 185));
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPadding(4);
        return cell;
    }

    private PdfPCell createPdfCell(String text, int align) {
        com.lowagie.text.Font font = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.BLACK);
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "", font));
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPadding(3);
        return cell;
    }

    private PdfPCell createPdfBoldCell(String text, int align) {
        com.lowagie.text.Font font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, Color.BLACK);
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "", font));
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPadding(3);
        return cell;
    }

    private void addPdfSectionHeader(PdfPTable table, String section) {
        com.lowagie.text.Font font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9.5f, Color.DARK_GRAY);
        PdfPCell cell = new PdfPCell(new Phrase(section, font));
        cell.setColspan(2);
        cell.setBackgroundColor(new Color(230, 236, 245));
        cell.setPadding(5);
        table.addCell(cell);
    }

    private void addPdfSubSectionHeader(PdfPTable table, String section) {
        com.lowagie.text.Font font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, Color.DARK_GRAY);
        PdfPCell cell = new PdfPCell(new Phrase(section, font));
        cell.setColspan(2);
        cell.setBackgroundColor(new Color(245, 245, 245));
        cell.setPadding(4);
        table.addCell(cell);
    }

    private void addPdfRow(PdfPTable table, String label, String amount, boolean bold) {
        com.lowagie.text.Font font = bold
                ? FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, Color.BLACK)
                : FontFactory.getFont(FontFactory.HELVETICA, 8, Color.BLACK);
        PdfPCell c1 = new PdfPCell(new Phrase(label, font));
        c1.setPadding(4);
        PdfPCell c2 = new PdfPCell(new Phrase(amount, font));
        c2.setHorizontalAlignment(Element.ALIGN_RIGHT);
        c2.setPadding(4);
        table.addCell(c1);
        table.addCell(c2);
    }

    private String formatMoney(BigDecimal val) {
        if (val == null) return "0.00";
        return String.format("%,.2f", val.doubleValue());
    }
}

