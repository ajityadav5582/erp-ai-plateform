package com.erp.business.reports.tax.irdaudit;

import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.Annexure13Response;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.Annexure13Row;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.BalanceConfirmationResponse;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.OneLakhPartiesResponse;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.OneLakhPartyRow;
import com.erp.business.reports.tax.irdaudit.IrdAuditDtos.WalkInPosSummary;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.util.List;

/**
 * Generates statutory IRD Audit Pack exports (Excel, UTF-8 BOM CSV, and A4 PDF confirmation letters).
 */
@Service
public class IrdAuditExportService {

    private static final Color PDF_HEADER_BG = new Color(30, 58, 95);
    private static final Color PDF_SUBHEADER_BG = new Color(241, 245, 249);
    private static final Color PDF_ACCENT_BG = new Color(239, 246, 255);
    private static final Color PDF_WARN_BG = new Color(254, 243, 199);
    private static final Color PDF_BORDER = new Color(203, 213, 225);

    public byte[] exportOneLakhPartiesExcel(OneLakhPartiesResponse report) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("One Lakh Above");
            Styles styles = createExcelStyles(workbook);

            int colCount = 22;
            int rowIdx = 0;

            rowIdx = addBannerRow(sheet, rowIdx, colCount,
                    defaultText(report.companyName(), "Company") +
                            (hasText(report.companyLegalName()) && !report.companyLegalName().equals(report.companyName())
                                    ? " (" + report.companyLegalName() + ")" : ""),
                    styles.title);
            rowIdx = addBannerRow(sheet, rowIdx, colCount,
                    "PAN: " + defaultText(report.companyPan(), "N/A")
                            + " | Address: " + defaultText(report.companyAddress(), "N/A"),
                    styles.subtitle);
            rowIdx = addBannerRow(sheet, rowIdx, colCount,
                    "One Lakh Above Party Report (रु १ लाख माथि कारोबार गर्ने पक्षहरू) | FY: "
                            + defaultText(report.fiscalYearCode(), String.valueOf(report.fiscalYearId()))
                            + " | Period: " + defaultText(report.periodStartBs(), "") + " to " + defaultText(report.periodEndBs(), "")
                            + " (" + report.periodStartAd() + " to " + report.periodEndAd() + ")"
                            + " | Threshold: NPR " + formatMoney(report.threshold())
                            + " | Filter: " + defaultText(report.partyTypeFilter(), "ALL"),
                    styles.subtitle);
            rowIdx++;

            String[] headers = {
                    "S.N.", "Party Type", "Party Name", "Party Code", "PAN Number", "Missing PAN",
                    "Address", "Phone", "Net Sales", "Sales VAT", "Gross Sales",
                    "Cash Sales", "Credit Sales", "Sales Returns",
                    "Net Purchases", "Purchase VAT", "Gross Purchases",
                    "Cash Purchases", "Credit Purchases", "Purchase Returns",
                    "Total Net Activity", "Total Gross Activity"
            };
            Row headerRow = sheet.createRow(rowIdx++);
            headerRow.setHeightInPoints(24);
            for (int c = 0; c < headers.length; c++) {
                Cell cell = headerRow.createCell(c);
                cell.setCellValue(headers[c]);
                cell.setCellStyle(styles.header);
            }

            BigDecimal sumSalesVat = BigDecimal.ZERO;
            BigDecimal sumCashSales = BigDecimal.ZERO;
            BigDecimal sumCreditSales = BigDecimal.ZERO;
            BigDecimal sumSalesReturns = BigDecimal.ZERO;
            BigDecimal sumPurchaseVat = BigDecimal.ZERO;
            BigDecimal sumCashPurchases = BigDecimal.ZERO;
            BigDecimal sumCreditPurchases = BigDecimal.ZERO;
            BigDecimal sumPurchaseReturns = BigDecimal.ZERO;
            BigDecimal sumTotalGross = BigDecimal.ZERO;

            int sn = 1;
            List<OneLakhPartyRow> entries = report.entries() == null ? List.of() : report.entries();
            for (OneLakhPartyRow entry : entries) {
                Row r = sheet.createRow(rowIdx++);
                createIntCell(r, 0, sn++, styles.center);
                createTextCell(r, 1, entry.partyType(), styles.text);
                createTextCell(r, 2, entry.partyName(), styles.text);
                createTextCell(r, 3, entry.partyCode(), styles.text);
                createTextCell(r, 4, entry.missingPan() ? "MISSING" : defaultText(entry.panNumber(), ""), styles.text);
                createTextCell(r, 5, entry.missingPan() ? "YES" : "NO", styles.center);
                createTextCell(r, 6, entry.address(), styles.text);
                createTextCell(r, 7, entry.phone(), styles.text);
                createMoneyCell(r, 8, entry.netTaxableSales(), styles.money);
                createMoneyCell(r, 9, entry.salesVat(), styles.money);
                createMoneyCell(r, 10, entry.grossSales(), styles.money);
                createMoneyCell(r, 11, entry.cashSales(), styles.money);
                createMoneyCell(r, 12, entry.creditSales(), styles.money);
                createMoneyCell(r, 13, entry.salesReturns(), styles.money);
                createMoneyCell(r, 14, entry.netTaxablePurchases(), styles.money);
                createMoneyCell(r, 15, entry.purchaseVat(), styles.money);
                createMoneyCell(r, 16, entry.grossPurchases(), styles.money);
                createMoneyCell(r, 17, entry.cashPurchases(), styles.money);
                createMoneyCell(r, 18, entry.creditPurchases(), styles.money);
                createMoneyCell(r, 19, entry.purchaseReturns(), styles.money);
                createMoneyCell(r, 20, entry.totalNetActivity(), styles.money);
                createMoneyCell(r, 21, entry.totalGrossActivity(), styles.money);

                sumSalesVat = sumSalesVat.add(safe(entry.salesVat()));
                sumCashSales = sumCashSales.add(safe(entry.cashSales()));
                sumCreditSales = sumCreditSales.add(safe(entry.creditSales()));
                sumSalesReturns = sumSalesReturns.add(safe(entry.salesReturns()));
                sumPurchaseVat = sumPurchaseVat.add(safe(entry.purchaseVat()));
                sumCashPurchases = sumCashPurchases.add(safe(entry.cashPurchases()));
                sumCreditPurchases = sumCreditPurchases.add(safe(entry.creditPurchases()));
                sumPurchaseReturns = sumPurchaseReturns.add(safe(entry.purchaseReturns()));
                sumTotalGross = sumTotalGross.add(safe(entry.totalGrossActivity()));
            }

            Row totalRow = sheet.createRow(rowIdx);
            createTextCell(totalRow, 0, "", styles.totalLabel);
            createTextCell(totalRow, 1, "TOTAL", styles.totalLabel);
            createTextCell(totalRow, 2, entries.size() + " Parties (Missing PAN: " + report.missingPanCount() + ")", styles.totalLabel);
            for (int c = 3; c <= 7; c++) {
                createTextCell(totalRow, c, "", styles.totalLabel);
            }
            createMoneyCell(totalRow, 8, report.totalNetSales(), styles.totalMoney);
            createMoneyCell(totalRow, 9, sumSalesVat, styles.totalMoney);
            createMoneyCell(totalRow, 10, report.totalGrossSales(), styles.totalMoney);
            createMoneyCell(totalRow, 11, sumCashSales, styles.totalMoney);
            createMoneyCell(totalRow, 12, sumCreditSales, styles.totalMoney);
            createMoneyCell(totalRow, 13, sumSalesReturns, styles.totalMoney);
            createMoneyCell(totalRow, 14, report.totalNetPurchases(), styles.totalMoney);
            createMoneyCell(totalRow, 15, sumPurchaseVat, styles.totalMoney);
            createMoneyCell(totalRow, 16, report.totalGrossPurchases(), styles.totalMoney);
            createMoneyCell(totalRow, 17, sumCashPurchases, styles.totalMoney);
            createMoneyCell(totalRow, 18, sumCreditPurchases, styles.totalMoney);
            createMoneyCell(totalRow, 19, sumPurchaseReturns, styles.totalMoney);
            createMoneyCell(totalRow, 20, report.totalNetActivity(), styles.totalMoney);
            createMoneyCell(totalRow, 21, sumTotalGross, styles.totalMoney);

            autoSizeColumns(sheet, headers.length);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate One Lakh Above Excel export", ex);
        }
    }

    public byte[] exportAnnexure13Excel(Annexure13Response report) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Annexure 13");
            Styles styles = createExcelStyles(workbook);

            int colCount = 19;
            int rowIdx = 0;

            rowIdx = addBannerRow(sheet, rowIdx, colCount,
                    defaultText(report.companyName(), "Company") +
                            (hasText(report.companyLegalName()) && !report.companyLegalName().equals(report.companyName())
                                    ? " (" + report.companyLegalName() + ")" : ""),
                    styles.title);
            rowIdx = addBannerRow(sheet, rowIdx, colCount,
                    "PAN: " + defaultText(report.companyPan(), "N/A")
                            + " | Address: " + defaultText(report.companyAddress(), "N/A"),
                    styles.subtitle);
            rowIdx = addBannerRow(sheet, rowIdx, colCount,
                    "IRD Annexure 13 (अनुसूची-१३) — Annual Party-Wise Sales & Purchase Summary | FY: "
                            + defaultText(report.fiscalYearCode(), String.valueOf(report.fiscalYearId()))
                            + " | Period: " + defaultText(report.periodStartBs(), "") + " to " + defaultText(report.periodEndBs(), "")
                            + " (" + report.periodStartAd() + " to " + report.periodEndAd() + ")",
                    styles.subtitle);
            rowIdx++;

            String[] headers = {
                    "S.N.", "Party Type", "Party Name (पार्टीको नाम)", "PAN Number (स्थायी लेखा नं.)", "Missing PAN",
                    "Opening Balance", "Opening Side",
                    "Net Sales (खुद बिक्री)", "Sales VAT (बिक्री कर)", "Gross Sales", "Cash Sales", "Credit Sales",
                    "Net Purchases (खुद खरिद)", "Purchase VAT (खरिद कर)", "Gross Purchases", "Cash Purchases", "Credit Purchases",
                    "Closing Balance", "Closing Side"
            };
            Row headerRow = sheet.createRow(rowIdx++);
            headerRow.setHeightInPoints(26);
            for (int c = 0; c < headers.length; c++) {
                Cell cell = headerRow.createCell(c);
                cell.setCellValue(headers[c]);
                cell.setCellStyle(styles.header);
            }

            BigDecimal sumCashSales = BigDecimal.ZERO;
            BigDecimal sumCreditSales = BigDecimal.ZERO;
            BigDecimal sumCashPurchases = BigDecimal.ZERO;
            BigDecimal sumCreditPurchases = BigDecimal.ZERO;

            List<Annexure13Row> entries = report.entries() == null ? List.of() : report.entries();
            for (Annexure13Row entry : entries) {
                Row r = sheet.createRow(rowIdx++);
                createIntCell(r, 0, entry.sn(), styles.center);
                createTextCell(r, 1, entry.partyType(), styles.text);
                createTextCell(r, 2, entry.partyName(), styles.text);
                createTextCell(r, 3, entry.missingPan() ? "MISSING" : defaultText(entry.panNumber(), ""), styles.text);
                createTextCell(r, 4, entry.missingPan() ? "YES" : "NO", styles.center);
                createMoneyCell(r, 5, entry.openingBalance(), styles.money);
                createTextCell(r, 6, entry.openingBalanceSide(), styles.center);
                createMoneyCell(r, 7, entry.netTaxableSales(), styles.money);
                createMoneyCell(r, 8, entry.salesVat(), styles.money);
                createMoneyCell(r, 9, entry.grossSales(), styles.money);
                createMoneyCell(r, 10, entry.cashSales(), styles.money);
                createMoneyCell(r, 11, entry.creditSales(), styles.money);
                createMoneyCell(r, 12, entry.netTaxablePurchases(), styles.money);
                createMoneyCell(r, 13, entry.purchaseVat(), styles.money);
                createMoneyCell(r, 14, entry.grossPurchases(), styles.money);
                createMoneyCell(r, 15, entry.cashPurchases(), styles.money);
                createMoneyCell(r, 16, entry.creditPurchases(), styles.money);
                createMoneyCell(r, 17, entry.closingBalance(), styles.money);
                createTextCell(r, 18, entry.closingBalanceSide(), styles.center);

                sumCashSales = sumCashSales.add(safe(entry.cashSales()));
                sumCreditSales = sumCreditSales.add(safe(entry.creditSales()));
                sumCashPurchases = sumCashPurchases.add(safe(entry.cashPurchases()));
                sumCreditPurchases = sumCreditPurchases.add(safe(entry.creditPurchases()));
            }

            Row totalRow = sheet.createRow(rowIdx++);
            createTextCell(totalRow, 0, "", styles.totalLabel);
            createTextCell(totalRow, 1, "TOTAL", styles.totalLabel);
            createTextCell(totalRow, 2, entries.size() + " Parties (Missing PAN: " + report.missingPanCount() + ")", styles.totalLabel);
            createTextCell(totalRow, 3, "", styles.totalLabel);
            createTextCell(totalRow, 4, "", styles.totalLabel);
            createMoneyCell(totalRow, 5, safe(report.totalOpeningSigned()).abs(), styles.totalMoney);
            createTextCell(totalRow, 6, signedSide(report.totalOpeningSigned()), styles.totalLabel);
            createMoneyCell(totalRow, 7, report.totalNetSales(), styles.totalMoney);
            createMoneyCell(totalRow, 8, report.totalSalesVat(), styles.totalMoney);
            createMoneyCell(totalRow, 9, report.totalGrossSales(), styles.totalMoney);
            createMoneyCell(totalRow, 10, sumCashSales, styles.totalMoney);
            createMoneyCell(totalRow, 11, sumCreditSales, styles.totalMoney);
            createMoneyCell(totalRow, 12, report.totalNetPurchases(), styles.totalMoney);
            createMoneyCell(totalRow, 13, report.totalPurchaseVat(), styles.totalMoney);
            createMoneyCell(totalRow, 14, report.totalGrossPurchases(), styles.totalMoney);
            createMoneyCell(totalRow, 15, sumCashPurchases, styles.totalMoney);
            createMoneyCell(totalRow, 16, sumCreditPurchases, styles.totalMoney);
            createMoneyCell(totalRow, 17, safe(report.totalClosingSigned()).abs(), styles.totalMoney);
            createTextCell(totalRow, 18, signedSide(report.totalClosingSigned()), styles.totalLabel);

            WalkInPosSummary walkIn = report.walkInPosSummary();
            if (walkIn != null && walkIn.transactionCount() > 0) {
                rowIdx++;
                Row footnoteRow = sheet.createRow(rowIdx);
                createTextCell(footnoteRow, 0, "*", styles.center);
                createTextCell(footnoteRow, 1, "POS_WALKIN", styles.text);
                createTextCell(footnoteRow, 2,
                        "Walk-in POS Customers (Anonymous / Un-invoiced) — " + walkIn.transactionCount() + " txns",
                        styles.text);
                createTextCell(footnoteRow, 3, "-", styles.center);
                createTextCell(footnoteRow, 4, "-", styles.center);
                createMoneyCell(footnoteRow, 5, BigDecimal.ZERO, styles.money);
                createTextCell(footnoteRow, 6, "-", styles.center);
                createMoneyCell(footnoteRow, 7, walkIn.netTaxableSales(), styles.money);
                createMoneyCell(footnoteRow, 8, walkIn.salesVat(), styles.money);
                createMoneyCell(footnoteRow, 9, walkIn.grossSales(), styles.money);
                createMoneyCell(footnoteRow, 10, walkIn.cashSales(), styles.money);
                createMoneyCell(footnoteRow, 11, walkIn.creditSales(), styles.money);
                for (int c = 12; c <= 16; c++) {
                    createMoneyCell(footnoteRow, c, BigDecimal.ZERO, styles.money);
                }
                createMoneyCell(footnoteRow, 17, BigDecimal.ZERO, styles.money);
                createTextCell(footnoteRow, 18, "-", styles.center);
            }

            autoSizeColumns(sheet, headers.length);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate Annexure 13 Excel export", ex);
        }
    }

    public byte[] exportAnnexure13Csv(Annexure13Response report) {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        appendCsvRow(sb,
                "S.N.", "Party Type", "Party Name (पार्टीको नाम)", "PAN Number", "Missing PAN",
                "Opening Balance", "Opening Side",
                "Net Sales", "Sales VAT", "Gross Sales", "Cash Sales", "Credit Sales",
                "Net Purchases", "Purchase VAT", "Gross Purchases", "Cash Purchases", "Credit Purchases",
                "Closing Balance", "Closing Side");

        List<Annexure13Row> entries = report.entries() == null ? List.of() : report.entries();
        for (Annexure13Row row : entries) {
            appendCsvRow(sb,
                    String.valueOf(row.sn()),
                    defaultText(row.partyType(), ""),
                    defaultText(row.partyName(), ""),
                    row.missingPan() ? "MISSING" : defaultText(row.panNumber(), ""),
                    row.missingPan() ? "YES" : "NO",
                    formatMoneyPlain(row.openingBalance()),
                    defaultText(row.openingBalanceSide(), "NIL"),
                    formatMoneyPlain(row.netTaxableSales()),
                    formatMoneyPlain(row.salesVat()),
                    formatMoneyPlain(row.grossSales()),
                    formatMoneyPlain(row.cashSales()),
                    formatMoneyPlain(row.creditSales()),
                    formatMoneyPlain(row.netTaxablePurchases()),
                    formatMoneyPlain(row.purchaseVat()),
                    formatMoneyPlain(row.grossPurchases()),
                    formatMoneyPlain(row.cashPurchases()),
                    formatMoneyPlain(row.creditPurchases()),
                    formatMoneyPlain(row.closingBalance()),
                    defaultText(row.closingBalanceSide(), "NIL"));
        }

        WalkInPosSummary walkIn = report.walkInPosSummary();
        if (walkIn != null && walkIn.transactionCount() > 0) {
            appendCsvRow(sb,
                    "*",
                    "POS_WALKIN",
                    "Walk-in POS Customers (Anonymous / Un-invoiced) - " + walkIn.transactionCount() + " txns",
                    "",
                    "NO",
                    "0.00",
                    "NIL",
                    formatMoneyPlain(walkIn.netTaxableSales()),
                    formatMoneyPlain(walkIn.salesVat()),
                    formatMoneyPlain(walkIn.grossSales()),
                    formatMoneyPlain(walkIn.cashSales()),
                    formatMoneyPlain(walkIn.creditSales()),
                    "0.00",
                    "0.00",
                    "0.00",
                    "0.00",
                    "0.00",
                    "0.00",
                    "NIL");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] exportBalanceConfirmationPdf(List<BalanceConfirmationResponse> letters) {
        if (letters == null || letters.isEmpty()) {
            throw new IllegalArgumentException("At least one balance confirmation letter is required for PDF export");
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(document, out);
            document.open();

            for (int i = 0; i < letters.size(); i++) {
                if (i > 0) {
                    document.newPage();
                }
                renderSingleConfirmationLetter(document, letters.get(i));
            }

            document.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate Balance Confirmation PDF", ex);
        }
    }

    private void renderSingleConfirmationLetter(Document document, BalanceConfirmationResponse letter) throws Exception {
        Font companyFont = devanagariFont(14, Font.BOLD, Color.WHITE);
        Font headerSubFont = devanagariFont(9, Font.NORMAL, Color.WHITE);
        Font titleFont = devanagariFont(13, Font.BOLD, PDF_HEADER_BG);
        Font subtitleFont = devanagariFont(9, Font.NORMAL, new Color(71, 85, 105));
        Font sectionFont = devanagariFont(9.5f, Font.BOLD, PDF_HEADER_BG);
        Font labelFont = devanagariFont(9, Font.BOLD, new Color(51, 65, 85));
        Font bodyFont = devanagariFont(9.5f, Font.NORMAL, new Color(15, 23, 42));
        Font amountFont = devanagariFont(9.5f, Font.BOLD, new Color(15, 23, 42));
        Font warnFont = devanagariFont(8.5f, Font.BOLD, new Color(146, 64, 14));

        // Company letterhead banner
        PdfPTable banner = new PdfPTable(1);
        banner.setWidthPercentage(100);
        PdfPCell bannerCell = new PdfPCell();
        bannerCell.setBackgroundColor(PDF_HEADER_BG);
        bannerCell.setBorder(Rectangle.NO_BORDER);
        bannerCell.setPadding(12);
        Paragraph compName = new Paragraph(defaultText(letter.companyName(), "Company"), companyFont);
        bannerCell.addElement(compName);
        if (hasText(letter.companyLegalName()) && !letter.companyLegalName().equals(letter.companyName())) {
            bannerCell.addElement(new Paragraph("Legal Name: " + letter.companyLegalName(), headerSubFont));
        }
        String contactLine = "PAN / VAT: " + defaultText(letter.companyPan(), "N/A")
                + " | Address: " + defaultText(letter.companyAddress(), "N/A");
        if (hasText(letter.companyPhone()) || hasText(letter.companyEmail())) {
            contactLine += " | Tel: " + defaultText(letter.companyPhone(), "-")
                    + " | Email: " + defaultText(letter.companyEmail(), "-");
        }
        bannerCell.addElement(new Paragraph(contactLine, headerSubFont));
        banner.addCell(bannerCell);
        banner.setSpacingAfter(12);
        document.add(banner);

        Paragraph title = new Paragraph("BALANCE CONFIRMATION LETTER", titleFont);
        title.setAlignment(Element.ALIGN_CENTER);
        document.add(title);

        Paragraph subtitle = new Paragraph(
                "Statutory Audit & Income Tax Act 2058 Confirmation | Fiscal Year: "
                        + defaultText(letter.fiscalYearCode(), String.valueOf(letter.fiscalYearId())),
                subtitleFont);
        subtitle.setAlignment(Element.ALIGN_CENTER);
        subtitle.setSpacingAfter(10);
        document.add(subtitle);

        // Date & Reference strip
        PdfPTable metaTable = new PdfPTable(new float[]{1f, 1f});
        metaTable.setWidthPercentage(100);
        metaTable.setSpacingAfter(10);

        PdfPCell toCell = new PdfPCell();
        toCell.setBorderColor(PDF_BORDER);
        toCell.setPadding(8);
        toCell.setBackgroundColor(PDF_SUBHEADER_BG);
        toCell.addElement(new Paragraph("TO PARTY (" + defaultText(letter.partyType(), "PARTY") + ")", sectionFont));
        toCell.addElement(new Paragraph(defaultText(letter.partyName(), "-"), labelFont));
        toCell.addElement(new Paragraph("Code: " + defaultText(letter.partyCode(), "-")
                + " | PAN: " + (letter.missingPan() ? "MISSING PAN" : defaultText(letter.partyPan(), "-")), bodyFont));
        toCell.addElement(new Paragraph("Address: " + defaultText(letter.partyAddress(), "-"), bodyFont));
        toCell.addElement(new Paragraph("Phone: " + defaultText(letter.partyPhone(), "-")
                + " | Email: " + defaultText(letter.partyEmail(), "-"), bodyFont));
        metaTable.addCell(toCell);

        PdfPCell periodCell = new PdfPCell();
        periodCell.setBorderColor(PDF_BORDER);
        periodCell.setPadding(8);
        periodCell.setBackgroundColor(PDF_SUBHEADER_BG);
        periodCell.addElement(new Paragraph("STATEMENT PERIOD & REFERENCE", sectionFont));
        periodCell.addElement(new Paragraph("Fiscal Year: " + defaultText(letter.fiscalYearCode(), "-"), bodyFont));
        periodCell.addElement(new Paragraph("Period (BS): " + defaultText(letter.periodStartBs(), "-")
                + " to " + defaultText(letter.periodEndBs(), "-"), bodyFont));
        periodCell.addElement(new Paragraph("Period (AD): " + letter.periodStartAd()
                + " to " + letter.periodEndAd(), bodyFont));
        periodCell.addElement(new Paragraph("As-Of Date: " + defaultText(letter.asOfDateBs(), "-")
                + " BS (" + letter.asOfDateAd() + " AD)", labelFont));
        metaTable.addCell(periodCell);
        document.add(metaTable);

        if (letter.missingPan()) {
            PdfPTable warnBox = new PdfPTable(1);
            warnBox.setWidthPercentage(100);
            warnBox.setSpacingAfter(8);
            PdfPCell warnCell = new PdfPCell(new Phrase(
                    "Audit Notice: Party PAN / VAT registration number is missing in master data. Update PAN before filing Annexure 13.",
                    warnFont));
            warnCell.setBackgroundColor(PDF_WARN_BG);
            warnCell.setBorderColor(new Color(245, 158, 11));
            warnCell.setPadding(6);
            warnBox.addCell(warnCell);
            document.add(warnBox);
        }

        Paragraph greeting = new Paragraph(
                "Dear Sir / Madam,\n"
                        + "In connection with the annual audit and statutory tax compliance of our books of accounts for Fiscal Year "
                        + defaultText(letter.fiscalYearCode(), "") + " ("
                        + defaultText(letter.periodStartBs(), "") + " to " + defaultText(letter.periodEndBs(), "")
                        + " BS), please find below the summary of your account balance as reflected in our General Ledger as of "
                        + defaultText(letter.asOfDateBs(), "") + " BS (" + letter.asOfDateAd() + " AD):",
                bodyFont);
        greeting.setSpacingAfter(10);
        document.add(greeting);

        // GL Subledger Balance Table
        PdfPTable glTable = new PdfPTable(new float[]{2.8f, 1.5f, 0.9f});
        glTable.setWidthPercentage(100);
        glTable.setSpacingAfter(10);
        addPdfHeaderCell(glTable, "GL Subledger Balance Summary", sectionFont);
        addPdfHeaderCell(glTable, "Amount (NPR)", sectionFont);
        addPdfHeaderCell(glTable, "Side", sectionFont);

        addPdfAmountRow(glTable, "Opening Balance (Brought Forward)", letter.openingBalance(), letter.openingSide(), bodyFont, amountFont);
        addPdfAmountRow(glTable, "Total Debit During Period (DR)", letter.periodDebit(), "DR", bodyFont, amountFont);
        addPdfAmountRow(glTable, "Total Credit During Period (CR)", letter.periodCredit(), "CR", bodyFont, amountFont);
        addPdfHighlightRow(glTable, "Closing Balance (As of " + defaultText(letter.asOfDateBs(), "") + " BS)",
                letter.closingBalance(), letter.closingSide(), labelFont, amountFont);
        document.add(glTable);

        // Operational Invoice Summary Table
        PdfPTable docTable = new PdfPTable(new float[]{2.8f, 1.5f});
        docTable.setWidthPercentage(100);
        docTable.setSpacingAfter(10);
        addPdfHeaderCell(docTable, "Supporting Trade & Settlement Summary (" + letter.invoiceCount() + " Active Documents)", sectionFont);
        addPdfHeaderCell(docTable, "Amount (NPR)", sectionFont);

        addPdfSimpleRow(docTable, "Total Invoiced Value (Gross)", formatMoney(letter.totalInvoicedAmount()), bodyFont);
        addPdfSimpleRow(docTable, "Total Credit / Debit Notes & Returns", formatMoney(letter.totalReturnedAmount()), bodyFont);
        addPdfSimpleRow(docTable, "Total Payments / Receipts Settled", formatMoney(letter.totalSettledAmount()), bodyFont);
        addPdfSimpleRow(docTable, "Document Outstanding Reference Balance", formatMoney(letter.outstandingInvoiceBalance()), labelFont);
        document.add(docTable);

        Paragraph closingNote = new Paragraph(
                "Kindly confirm that the above closing balance of NPR "
                        + formatMoney(letter.closingBalance()) + " (" + defaultText(letter.closingSide(), "NIL")
                        + ") agrees with your books of accounts by signing and affixing your company stamp below. "
                        + "If any discrepancy is observed, please mention the details in the remarks section.\n"
                        + "This confirmation is requested solely for statutory audit and IRD verification purposes.",
                bodyFont);
        closingNote.setSpacingAfter(14);
        document.add(closingNote);

        // Dual Seal & Signature block
        PdfPTable signTable = new PdfPTable(new float[]{1f, 1f});
        signTable.setWidthPercentage(100);

        PdfPCell companySign = new PdfPCell();
        companySign.setBorderColor(PDF_BORDER);
        companySign.setPadding(10);
        companySign.addElement(new Paragraph("For " + defaultText(letter.companyName(), "Company"), sectionFont));
        companySign.addElement(new Paragraph("\n\n______________________________", bodyFont));
        companySign.addElement(new Paragraph("Authorized Signatory & Company Seal", labelFont));
        companySign.addElement(new Paragraph("Name / Designation:", bodyFont));
        companySign.addElement(new Paragraph("Date:", bodyFont));
        signTable.addCell(companySign);

        PdfPCell partySign = new PdfPCell();
        partySign.setBorderColor(PDF_BORDER);
        partySign.setPadding(10);
        partySign.addElement(new Paragraph("Confirmation by " + defaultText(letter.partyName(), "Party"), sectionFont));
        partySign.addElement(new Paragraph("Balance Confirmed: [  ] Agreed   [  ] Discrepancy", bodyFont));
        partySign.addElement(new Paragraph("\n______________________________", bodyFont));
        partySign.addElement(new Paragraph("Authorized Signatory & Party Stamp", labelFont));
        partySign.addElement(new Paragraph("Remarks (if any):", bodyFont));
        signTable.addCell(partySign);

        document.add(signTable);
    }

    private Font devanagariFont(float size, int style, Color color) {
        try {
            ClassPathResource resource = new ClassPathResource("fonts/NotoSansDevanagari-Regular.ttf");
            if (resource.exists()) {
                try (InputStream is = resource.getInputStream()) {
                    byte[] fontBytes = is.readAllBytes();
                    BaseFont baseFont = BaseFont.createFont(
                            "NotoSansDevanagari-Regular.ttf",
                            BaseFont.IDENTITY_H,
                            BaseFont.EMBEDDED,
                            true,
                            fontBytes,
                            null);
                    return new Font(baseFont, size, style, color);
                }
            }
        } catch (Exception ignored) {
            // Fall back safely to Helvetica when no Devanagari TTF exists on classpath.
        }
        return FontFactory.getFont(FontFactory.HELVETICA, size, style, color);
    }

    private void addPdfHeaderCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(PDF_SUBHEADER_BG);
        cell.setBorderColor(PDF_BORDER);
        cell.setPadding(6);
        table.addCell(cell);
    }

    private void addPdfAmountRow(PdfPTable table, String label, BigDecimal amount, String side, Font labelFont, Font amountFont) {
        PdfPCell c1 = new PdfPCell(new Phrase(label, labelFont));
        c1.setBorderColor(PDF_BORDER);
        c1.setPadding(6);
        table.addCell(c1);

        PdfPCell c2 = new PdfPCell(new Phrase(formatMoney(amount), amountFont));
        c2.setBorderColor(PDF_BORDER);
        c2.setHorizontalAlignment(Element.ALIGN_RIGHT);
        c2.setPadding(6);
        table.addCell(c2);

        PdfPCell c3 = new PdfPCell(new Phrase(defaultText(side, "NIL"), labelFont));
        c3.setBorderColor(PDF_BORDER);
        c3.setHorizontalAlignment(Element.ALIGN_CENTER);
        c3.setPadding(6);
        table.addCell(c3);
    }

    private void addPdfHighlightRow(PdfPTable table, String label, BigDecimal amount, String side, Font labelFont, Font amountFont) {
        PdfPCell c1 = new PdfPCell(new Phrase(label, labelFont));
        c1.setBackgroundColor(PDF_ACCENT_BG);
        c1.setBorderColor(PDF_BORDER);
        c1.setPadding(7);
        table.addCell(c1);

        PdfPCell c2 = new PdfPCell(new Phrase(formatMoney(amount), amountFont));
        c2.setBackgroundColor(PDF_ACCENT_BG);
        c2.setBorderColor(PDF_BORDER);
        c2.setHorizontalAlignment(Element.ALIGN_RIGHT);
        c2.setPadding(7);
        table.addCell(c2);

        PdfPCell c3 = new PdfPCell(new Phrase(defaultText(side, "NIL"), labelFont));
        c3.setBackgroundColor(PDF_ACCENT_BG);
        c3.setBorderColor(PDF_BORDER);
        c3.setHorizontalAlignment(Element.ALIGN_CENTER);
        c3.setPadding(7);
        table.addCell(c3);
    }

    private void addPdfSimpleRow(PdfPTable table, String label, String value, Font font) {
        PdfPCell c1 = new PdfPCell(new Phrase(label, font));
        c1.setBorderColor(PDF_BORDER);
        c1.setPadding(5);
        table.addCell(c1);

        PdfPCell c2 = new PdfPCell(new Phrase(value, font));
        c2.setBorderColor(PDF_BORDER);
        c2.setHorizontalAlignment(Element.ALIGN_RIGHT);
        c2.setPadding(5);
        table.addCell(c2);
    }

    private int addBannerRow(Sheet sheet, int rowIdx, int colCount, String text, CellStyle style) {
        Row row = sheet.createRow(rowIdx);
        Cell cell = row.createCell(0);
        cell.setCellValue(text);
        cell.setCellStyle(style);
        sheet.addMergedRegion(new CellRangeAddress(rowIdx, rowIdx, 0, colCount - 1));
        return rowIdx + 1;
    }

    private Styles createExcelStyles(XSSFWorkbook workbook) {
        org.apache.poi.ss.usermodel.Font titleFont = workbook.createFont();
        titleFont.setBold(true);
        titleFont.setFontHeightInPoints((short) 13);
        CellStyle title = workbook.createCellStyle();
        title.setFont(titleFont);

        org.apache.poi.ss.usermodel.Font subFont = workbook.createFont();
        subFont.setFontHeightInPoints((short) 10);
        CellStyle subtitle = workbook.createCellStyle();
        subtitle.setFont(subFont);

        org.apache.poi.ss.usermodel.Font headerFont = workbook.createFont();
        headerFont.setBold(true);
        headerFont.setColor(IndexedColors.WHITE.getIndex());
        CellStyle header = workbook.createCellStyle();
        header.setFont(headerFont);
        header.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        header.setAlignment(HorizontalAlignment.CENTER);
        header.setVerticalAlignment(VerticalAlignment.CENTER);
        applyThinBorder(header);

        CellStyle text = workbook.createCellStyle();
        applyThinBorder(text);

        CellStyle center = workbook.createCellStyle();
        center.setAlignment(HorizontalAlignment.CENTER);
        applyThinBorder(center);

        DataFormat df = workbook.createDataFormat();
        CellStyle money = workbook.createCellStyle();
        money.setAlignment(HorizontalAlignment.RIGHT);
        money.setDataFormat(df.getFormat("#,##0.00"));
        applyThinBorder(money);

        org.apache.poi.ss.usermodel.Font totalFont = workbook.createFont();
        totalFont.setBold(true);
        CellStyle totalLabel = workbook.createCellStyle();
        totalLabel.setFont(totalFont);
        totalLabel.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        totalLabel.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        applyThinBorder(totalLabel);

        CellStyle totalMoney = workbook.createCellStyle();
        totalMoney.setFont(totalFont);
        totalMoney.setAlignment(HorizontalAlignment.RIGHT);
        totalMoney.setDataFormat(df.getFormat("#,##0.00"));
        totalMoney.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        totalMoney.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        applyThinBorder(totalMoney);

        return new Styles(title, subtitle, header, text, center, money, totalLabel, totalMoney);
    }

    private void applyThinBorder(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }

    private void createIntCell(Row row, int col, int value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private void createTextCell(Row row, int col, String value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value == null ? "" : value);
        cell.setCellStyle(style);
    }

    private void createMoneyCell(Row row, int col, BigDecimal value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(safe(value).doubleValue());
        cell.setCellStyle(style);
    }

    private void autoSizeColumns(Sheet sheet, int count) {
        for (int i = 0; i < count; i++) {
            sheet.autoSizeColumn(i);
            int width = sheet.getColumnWidth(i) + 512;
            sheet.setColumnWidth(i, Math.min(width, 12000));
        }
    }

    private void appendCsvRow(StringBuilder sb, String... values) {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escapeCsv(values[i]));
        }
        sb.append("\r\n");
    }

    private String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuote = value.contains(",") || value.contains("\"")
                || value.contains("\n") || value.contains("\r");
        if (!needsQuote) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static BigDecimal safe(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static String signedSide(BigDecimal signed) {
        if (signed == null || signed.compareTo(BigDecimal.ZERO) == 0) {
            return "NIL";
        }
        return signed.signum() > 0 ? "DR" : "CR";
    }

    private static String formatMoney(BigDecimal value) {
        return new DecimalFormat("#,##0.00").format(safe(value));
    }

    private static String formatMoneyPlain(BigDecimal value) {
        return safe(value).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String defaultText(String value, String fallback) {
        return hasText(value) ? value.trim() : fallback;
    }

    private record Styles(
            CellStyle title,
            CellStyle subtitle,
            CellStyle header,
            CellStyle text,
            CellStyle center,
            CellStyle money,
            CellStyle totalLabel,
            CellStyle totalMoney
    ) {
    }
}
