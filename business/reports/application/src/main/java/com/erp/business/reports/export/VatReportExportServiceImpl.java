package com.erp.business.reports.export;

import com.erp.business.reports.tax.vat.VatSummaryReportResponse;
import com.erp.business.reports.vat.annex10.VatReturnResponse;
import com.erp.business.reports.vat.annex5.Annex5SalesBookResponse;
import com.erp.business.reports.vat.annex7.Annex7DebitNoteResponse;
import com.erp.business.reports.vat.annex8.Annex8PurchaseBookResponse;
import com.erp.business.reports.vat.annex9.Annex9CreditNoteResponse;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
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
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;

@Slf4j
@Service
public class VatReportExportServiceImpl implements VatReportExportService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    // Devanagari-capable font for Nepali text in PDFs; falls back to Helvetica if TTF missing.
    private com.lowagie.text.Font devanagariFont(float size, int style, Color color) {
        try {
            ClassPathResource resource = new ClassPathResource("fonts/NotoSansDevanagari-Regular.ttf");
            if (resource.exists()) {
                BaseFont baseFont = BaseFont.createFont(
                        resource.getFile().getAbsolutePath(),
                        BaseFont.IDENTITY_H,
                        BaseFont.EMBEDDED);
                return new com.lowagie.text.Font(baseFont, size, style, color);
            }
        } catch (Exception e) {
            log.debug("Devanagari TTF font not available, falling back to Helvetica: {}", e.getMessage());
        }
        return FontFactory.getFont(FontFactory.HELVETICA, size, style, color);
    }

    private com.lowagie.text.Font devanagariBold(float size, Color color) {
        return devanagariFont(size, com.lowagie.text.Font.BOLD, color);
    }

    // =========================================================================
    // ANNEX 5: SALES BOOK
    // =========================================================================

    @Override
    public byte[] exportAnnex5Excel(Annex5SalesBookResponse data) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Annex 5 - Sales Book");
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle numStyle = createNumberStyle(wb);
            CellStyle boldNumStyle = createBoldNumberStyle(wb);

            int rowIdx = createTitleBanner(sheet, wb, "Government of Nepal - IRD Annex 5 (Sales Book / बिक्री खाता)",
                    data.companyName(), data.companyPan(), data.fiscalYearCode(), data.nepaliMonthName());

            Row header = sheet.createRow(rowIdx++);
            String[] cols = {"S.N.", "Invoice No", "Date (BS)", "Date (AD)", "Customer Name", "Customer PAN",
                    "Taxable Amount", "Exempt Amount", "Zero Rated", "VAT Amount", "Total Amount", "Source", "Status"};
            for (int i = 0; i < cols.length; i++) {
                Cell c = header.createCell(i);
                c.setCellValue(cols[i]);
                c.setCellStyle(headerStyle);
            }

            int sn = 1;
            if (data.entries() != null) {
                for (Annex5SalesBookResponse.SalesBookRow r : data.entries()) {
                    Row row = sheet.createRow(rowIdx++);
                    row.createCell(0).setCellValue(sn++);
                    row.createCell(1).setCellValue(r.invoiceNumber() != null ? r.invoiceNumber() : "");
                    row.createCell(2).setCellValue(r.invoiceDateNp() != null ? r.invoiceDateNp() : "");
                    row.createCell(3).setCellValue(r.invoiceDate() != null ? r.invoiceDate().format(DATE_FMT) : "");
                    row.createCell(4).setCellValue(r.customerName() != null ? r.customerName() : "Cash Customer");
                    row.createCell(5).setCellValue(r.customerPan() != null ? r.customerPan() : "");

                    setNumCell(row, 6, r.taxableAmount(), numStyle);
                    setNumCell(row, 7, r.exemptAmount(), numStyle);
                    setNumCell(row, 8, r.zeroRatedAmount(), numStyle);
                    setNumCell(row, 9, r.vatAmount(), numStyle);
                    setNumCell(row, 10, r.totalAmount(), numStyle);

                    row.createCell(11).setCellValue(r.source() != null ? r.source() : "");
                    row.createCell(12).setCellValue(r.status() != null ? r.status() : "");
                }
            }

            // Totals Row
            Row totalRow = sheet.createRow(rowIdx);
            Cell totalLabel = totalRow.createCell(0);
            totalLabel.setCellValue("Total");
            totalLabel.setCellStyle(boldNumStyle);

            setNumCell(totalRow, 6, data.totalTaxableAmount(), boldNumStyle);
            setNumCell(totalRow, 7, data.totalExemptAmount(), boldNumStyle);
            setNumCell(totalRow, 8, data.totalZeroRatedAmount(), boldNumStyle);
            setNumCell(totalRow, 9, data.totalVatAmount(), boldNumStyle);
            setNumCell(totalRow, 10, data.grandTotalAmount(), boldNumStyle);

            for (int i = 0; i < cols.length; i++) {
                sheet.autoSizeColumn(i);
            }

            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate Annex 5 Excel", ex);
            throw new RuntimeException("Excel export failed: " + ex.getMessage(), ex);
        }
    }

    @Override
    public byte[] exportAnnex5Pdf(Annex5SalesBookResponse data) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 15, 15, 20, 20);
            PdfWriter.getInstance(doc, out);
            doc.open();

            addPdfHeader(doc, "Government of Nepal - IRD Annex 5 (Sales Book)",
                    data.companyName(), data.companyPan(), data.fiscalYearCode(), data.nepaliMonthName());

            PdfPTable table = new PdfPTable(new float[]{1.5f, 3f, 2.5f, 2.5f, 4f, 2.5f, 3f, 2.5f, 2.5f, 2.5f, 3f, 2f});
            table.setWidthPercentage(100);
            table.setHeaderRows(1);

            String[] headers = {"SN", "Invoice No", "Date(BS)", "Date(AD)", "Customer", "PAN", "Taxable", "Exempt", "Zero-R", "VAT", "Total", "Status"};
            for (String h : headers) {
                table.addCell(createPdfHeaderCell(h));
            }

            int sn = 1;
            if (data.entries() != null) {
                for (Annex5SalesBookResponse.SalesBookRow r : data.entries()) {
                    table.addCell(createPdfCell(String.valueOf(sn++), Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(r.invoiceNumber(), Element.ALIGN_LEFT));
                    table.addCell(createPdfCell(r.invoiceDateNp(), Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(r.invoiceDate() != null ? r.invoiceDate().format(DATE_FMT) : "", Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(r.customerName() != null ? r.customerName() : "Cash", Element.ALIGN_LEFT));
                    table.addCell(createPdfCell(r.customerPan(), Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(formatMoney(r.taxableAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(formatMoney(r.exemptAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(formatMoney(r.zeroRatedAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(formatMoney(r.vatAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(formatMoney(r.totalAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(r.status(), Element.ALIGN_CENTER));
                }
            }

            // Totals
            PdfPCell totalCell = new PdfPCell(new Phrase("Total", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8)));
            totalCell.setColspan(6);
            totalCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            table.addCell(totalCell);
            table.addCell(createPdfBoldCell(formatMoney(data.totalTaxableAmount()), Element.ALIGN_RIGHT));
            table.addCell(createPdfBoldCell(formatMoney(data.totalExemptAmount()), Element.ALIGN_RIGHT));
            table.addCell(createPdfBoldCell(formatMoney(data.totalZeroRatedAmount()), Element.ALIGN_RIGHT));
            table.addCell(createPdfBoldCell(formatMoney(data.totalVatAmount()), Element.ALIGN_RIGHT));
            table.addCell(createPdfBoldCell(formatMoney(data.grandTotalAmount()), Element.ALIGN_RIGHT));
            table.addCell(createPdfCell("", Element.ALIGN_CENTER));

            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate Annex 5 PDF", ex);
            throw new RuntimeException("PDF export failed: " + ex.getMessage(), ex);
        }
    }

    // =========================================================================
    // ANNEX 7: DEBIT NOTE REGISTER (PURCHASE RETURN)
    // =========================================================================

    @Override
    public byte[] exportAnnex7Excel(Annex7DebitNoteResponse data) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Annex 7 - Debit Note");
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle numStyle = createNumberStyle(wb);
            CellStyle boldNumStyle = createBoldNumberStyle(wb);

            int rowIdx = createTitleBanner(sheet, wb, "Government of Nepal - IRD Annex 7 (Purchase Return / Debit Note)",
                    data.companyName(), data.companyPan(), data.fiscalYearCode(), data.nepaliMonthName());

            Row header = sheet.createRow(rowIdx++);
            String[] cols = {"S.N.", "Debit Note No", "Date (BS)", "Date (AD)", "Original Inv No", "Supplier Name", "Supplier PAN",
                    "Taxable Amount", "Exempt Amount", "VAT Amount", "Total Amount", "Reason", "Status"};
            for (int i = 0; i < cols.length; i++) {
                Cell c = header.createCell(i);
                c.setCellValue(cols[i]);
                c.setCellStyle(headerStyle);
            }

            int sn = 1;
            if (data.entries() != null) {
                for (Annex7DebitNoteResponse.DebitNoteRow r : data.entries()) {
                    Row row = sheet.createRow(rowIdx++);
                    row.createCell(0).setCellValue(sn++);
                    row.createCell(1).setCellValue(r.debitNoteNumber() != null ? r.debitNoteNumber() : "");
                    row.createCell(2).setCellValue(r.returnDateNp() != null ? r.returnDateNp() : "");
                    row.createCell(3).setCellValue(r.returnDate() != null ? r.returnDate().format(DATE_FMT) : "");
                    row.createCell(4).setCellValue(r.originalInvoiceNumber() != null ? r.originalInvoiceNumber() : "");
                    row.createCell(5).setCellValue(r.supplierName() != null ? r.supplierName() : "");
                    row.createCell(6).setCellValue(r.supplierPan() != null ? r.supplierPan() : "");

                    setNumCell(row, 7, r.taxableAmount(), numStyle);
                    setNumCell(row, 8, r.exemptAmount(), numStyle);
                    setNumCell(row, 9, r.vatAmount(), numStyle);
                    setNumCell(row, 10, r.totalAmount(), numStyle);

                    row.createCell(11).setCellValue(r.reason() != null ? r.reason() : "");
                    row.createCell(12).setCellValue(r.status() != null ? r.status() : "");
                }
            }

            // Totals Row
            Row totalRow = sheet.createRow(rowIdx);
            Cell totalLabel = totalRow.createCell(0);
            totalLabel.setCellValue("Total");
            totalLabel.setCellStyle(boldNumStyle);

            setNumCell(totalRow, 7, data.totalTaxableAmount(), boldNumStyle);
            setNumCell(totalRow, 8, data.totalExemptAmount(), boldNumStyle);
            setNumCell(totalRow, 9, data.totalVatAmount(), boldNumStyle);
            setNumCell(totalRow, 10, data.grandTotalAmount(), boldNumStyle);

            for (int i = 0; i < cols.length; i++) {
                sheet.autoSizeColumn(i);
            }

            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate Annex 7 Excel", ex);
            throw new RuntimeException("Excel export failed: " + ex.getMessage(), ex);
        }
    }

    @Override
    public byte[] exportAnnex7Pdf(Annex7DebitNoteResponse data) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 15, 15, 20, 20);
            PdfWriter.getInstance(doc, out);
            doc.open();

            addPdfHeader(doc, "Government of Nepal - IRD Annex 7 (Purchase Return / Debit Note)",
                    data.companyName(), data.companyPan(), data.fiscalYearCode(), data.nepaliMonthName());

            PdfPTable table = new PdfPTable(new float[]{1.5f, 3f, 2.5f, 2.5f, 3f, 4f, 2.5f, 3f, 2.5f, 2.5f, 3f, 3f});
            table.setWidthPercentage(100);
            table.setHeaderRows(1);

            String[] headers = {"SN", "Debit Note", "Date(BS)", "Date(AD)", "Orig Inv", "Supplier", "PAN", "Taxable", "Exempt", "VAT", "Total", "Reason"};
            for (String h : headers) {
                table.addCell(createPdfHeaderCell(h));
            }

            int sn = 1;
            if (data.entries() != null) {
                for (Annex7DebitNoteResponse.DebitNoteRow r : data.entries()) {
                    table.addCell(createPdfCell(String.valueOf(sn++), Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(r.debitNoteNumber(), Element.ALIGN_LEFT));
                    table.addCell(createPdfCell(r.returnDateNp(), Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(r.returnDate() != null ? r.returnDate().format(DATE_FMT) : "", Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(r.originalInvoiceNumber(), Element.ALIGN_LEFT));
                    table.addCell(createPdfCell(r.supplierName(), Element.ALIGN_LEFT));
                    table.addCell(createPdfCell(r.supplierPan(), Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(formatMoney(r.taxableAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(formatMoney(r.exemptAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(formatMoney(r.vatAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(formatMoney(r.totalAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(r.reason(), Element.ALIGN_LEFT));
                }
            }

            PdfPCell totalCell = new PdfPCell(new Phrase("Total", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8)));
            totalCell.setColspan(7);
            totalCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            table.addCell(totalCell);
            table.addCell(createPdfBoldCell(formatMoney(data.totalTaxableAmount()), Element.ALIGN_RIGHT));
            table.addCell(createPdfBoldCell(formatMoney(data.totalExemptAmount()), Element.ALIGN_RIGHT));
            table.addCell(createPdfBoldCell(formatMoney(data.totalVatAmount()), Element.ALIGN_RIGHT));
            table.addCell(createPdfBoldCell(formatMoney(data.grandTotalAmount()), Element.ALIGN_RIGHT));
            table.addCell(createPdfCell("", Element.ALIGN_CENTER));

            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate Annex 7 PDF", ex);
            throw new RuntimeException("PDF export failed: " + ex.getMessage(), ex);
        }
    }

    // =========================================================================
    // ANNEX 8: PURCHASE BOOK
    // =========================================================================

    @Override
    public byte[] exportAnnex8Excel(Annex8PurchaseBookResponse data) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Annex 8 - Purchase Book");
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle numStyle = createNumberStyle(wb);
            CellStyle boldNumStyle = createBoldNumberStyle(wb);

            int rowIdx = createTitleBanner(sheet, wb, "Government of Nepal - IRD Annex 8 (Purchase Book / खरिद खाता)",
                    data.companyName(), data.companyPan(), data.fiscalYearCode(), data.nepaliMonthName());

            Row header = sheet.createRow(rowIdx++);
            String[] cols = {"S.N.", "Invoice No", "Date (BS)", "Date (AD)", "Supplier Name", "Supplier PAN",
                    "Taxable Amount", "Exempt Amount", "VAT Amount", "Total Amount", "Status"};
            for (int i = 0; i < cols.length; i++) {
                Cell c = header.createCell(i);
                c.setCellValue(cols[i]);
                c.setCellStyle(headerStyle);
            }

            int sn = 1;
            if (data.entries() != null) {
                for (Annex8PurchaseBookResponse.PurchaseBookRow r : data.entries()) {
                    Row row = sheet.createRow(rowIdx++);
                    row.createCell(0).setCellValue(sn++);
                    row.createCell(1).setCellValue(r.invoiceNumber() != null ? r.invoiceNumber() : "");
                    row.createCell(2).setCellValue(r.invoiceDateNp() != null ? r.invoiceDateNp() : "");
                    row.createCell(3).setCellValue(r.invoiceDate() != null ? r.invoiceDate().format(DATE_FMT) : "");
                    row.createCell(4).setCellValue(r.supplierName() != null ? r.supplierName() : "");
                    row.createCell(5).setCellValue(r.supplierPan() != null ? r.supplierPan() : "");

                    setNumCell(row, 6, r.taxableAmount(), numStyle);
                    setNumCell(row, 7, r.exemptAmount(), numStyle);
                    setNumCell(row, 8, r.vatAmount(), numStyle);
                    setNumCell(row, 9, r.totalAmount(), numStyle);

                    row.createCell(10).setCellValue(r.status() != null ? r.status() : "");
                }
            }

            Row totalRow = sheet.createRow(rowIdx);
            Cell totalLabel = totalRow.createCell(0);
            totalLabel.setCellValue("Total");
            totalLabel.setCellStyle(boldNumStyle);

            setNumCell(totalRow, 6, data.totalTaxableAmount(), boldNumStyle);
            setNumCell(totalRow, 7, data.totalExemptAmount(), boldNumStyle);
            setNumCell(totalRow, 8, data.totalVatAmount(), boldNumStyle);
            setNumCell(totalRow, 9, data.grandTotalAmount(), boldNumStyle);

            for (int i = 0; i < cols.length; i++) {
                sheet.autoSizeColumn(i);
            }

            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate Annex 8 Excel", ex);
            throw new RuntimeException("Excel export failed: " + ex.getMessage(), ex);
        }
    }

    @Override
    public byte[] exportAnnex8Pdf(Annex8PurchaseBookResponse data) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 15, 15, 20, 20);
            PdfWriter.getInstance(doc, out);
            doc.open();

            addPdfHeader(doc, "Government of Nepal - IRD Annex 8 (Purchase Book)",
                    data.companyName(), data.companyPan(), data.fiscalYearCode(), data.nepaliMonthName());

            PdfPTable table = new PdfPTable(new float[]{1.5f, 3.5f, 2.5f, 2.5f, 4.5f, 2.5f, 3f, 2.5f, 2.5f, 3f, 2f});
            table.setWidthPercentage(100);
            table.setHeaderRows(1);

            String[] headers = {"SN", "Invoice No", "Date(BS)", "Date(AD)", "Supplier", "PAN", "Taxable", "Exempt", "VAT", "Total", "Status"};
            for (String h : headers) {
                table.addCell(createPdfHeaderCell(h));
            }

            int sn = 1;
            if (data.entries() != null) {
                for (Annex8PurchaseBookResponse.PurchaseBookRow r : data.entries()) {
                    table.addCell(createPdfCell(String.valueOf(sn++), Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(r.invoiceNumber(), Element.ALIGN_LEFT));
                    table.addCell(createPdfCell(r.invoiceDateNp(), Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(r.invoiceDate() != null ? r.invoiceDate().format(DATE_FMT) : "", Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(r.supplierName(), Element.ALIGN_LEFT));
                    table.addCell(createPdfCell(r.supplierPan(), Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(formatMoney(r.taxableAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(formatMoney(r.exemptAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(formatMoney(r.vatAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(formatMoney(r.totalAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(r.status(), Element.ALIGN_CENTER));
                }
            }

            PdfPCell totalCell = new PdfPCell(new Phrase("Total", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8)));
            totalCell.setColspan(6);
            totalCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            table.addCell(totalCell);
            table.addCell(createPdfBoldCell(formatMoney(data.totalTaxableAmount()), Element.ALIGN_RIGHT));
            table.addCell(createPdfBoldCell(formatMoney(data.totalExemptAmount()), Element.ALIGN_RIGHT));
            table.addCell(createPdfBoldCell(formatMoney(data.totalVatAmount()), Element.ALIGN_RIGHT));
            table.addCell(createPdfBoldCell(formatMoney(data.grandTotalAmount()), Element.ALIGN_RIGHT));
            table.addCell(createPdfCell("", Element.ALIGN_CENTER));

            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate Annex 8 PDF", ex);
            throw new RuntimeException("PDF export failed: " + ex.getMessage(), ex);
        }
    }

    // =========================================================================
    // ANNEX 9: CREDIT NOTE REGISTER (SALES RETURN)
    // =========================================================================

    @Override
    public byte[] exportAnnex9Excel(Annex9CreditNoteResponse data) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Annex 9 - Credit Note");
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle numStyle = createNumberStyle(wb);
            CellStyle boldNumStyle = createBoldNumberStyle(wb);

            int rowIdx = createTitleBanner(sheet, wb, "Government of Nepal - IRD Annex 9 (Sales Return / Credit Note)",
                    data.companyName(), data.companyPan(), data.fiscalYearCode(), data.nepaliMonthName());

            Row header = sheet.createRow(rowIdx++);
            String[] cols = {"S.N.", "Credit Note No", "Date (BS)", "Date (AD)", "Original Inv No", "Customer Name", "Customer PAN",
                    "Taxable Amount", "Exempt Amount", "VAT Amount", "Total Amount", "Reason", "Status"};
            for (int i = 0; i < cols.length; i++) {
                Cell c = header.createCell(i);
                c.setCellValue(cols[i]);
                c.setCellStyle(headerStyle);
            }

            int sn = 1;
            if (data.entries() != null) {
                for (Annex9CreditNoteResponse.CreditNoteRow r : data.entries()) {
                    Row row = sheet.createRow(rowIdx++);
                    row.createCell(0).setCellValue(sn++);
                    row.createCell(1).setCellValue(r.creditNoteNumber() != null ? r.creditNoteNumber() : "");
                    row.createCell(2).setCellValue(r.returnDateNp() != null ? r.returnDateNp() : "");
                    row.createCell(3).setCellValue(r.returnDate() != null ? r.returnDate().format(DATE_FMT) : "");
                    row.createCell(4).setCellValue(r.originalInvoiceNumber() != null ? r.originalInvoiceNumber() : "");
                    row.createCell(5).setCellValue(r.customerName() != null ? r.customerName() : "");
                    row.createCell(6).setCellValue(r.customerPan() != null ? r.customerPan() : "");

                    setNumCell(row, 7, r.taxableAmount(), numStyle);
                    setNumCell(row, 8, r.exemptAmount(), numStyle);
                    setNumCell(row, 9, r.vatAmount(), numStyle);
                    setNumCell(row, 10, r.totalAmount(), numStyle);

                    row.createCell(11).setCellValue(r.reason() != null ? r.reason() : "");
                    row.createCell(12).setCellValue(r.status() != null ? r.status() : "");
                }
            }

            Row totalRow = sheet.createRow(rowIdx);
            Cell totalLabel = totalRow.createCell(0);
            totalLabel.setCellValue("Total");
            totalLabel.setCellStyle(boldNumStyle);

            setNumCell(totalRow, 7, data.totalTaxableAmount(), boldNumStyle);
            setNumCell(totalRow, 8, data.totalExemptAmount(), boldNumStyle);
            setNumCell(totalRow, 9, data.totalVatAmount(), boldNumStyle);
            setNumCell(totalRow, 10, data.grandTotalAmount(), boldNumStyle);

            for (int i = 0; i < cols.length; i++) {
                sheet.autoSizeColumn(i);
            }

            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate Annex 9 Excel", ex);
            throw new RuntimeException("Excel export failed: " + ex.getMessage(), ex);
        }
    }

    @Override
    public byte[] exportAnnex9Pdf(Annex9CreditNoteResponse data) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 15, 15, 20, 20);
            PdfWriter.getInstance(doc, out);
            doc.open();

            addPdfHeader(doc, "Government of Nepal - IRD Annex 9 (Sales Return / Credit Note)",
                    data.companyName(), data.companyPan(), data.fiscalYearCode(), data.nepaliMonthName());

            PdfPTable table = new PdfPTable(new float[]{1.5f, 3f, 2.5f, 2.5f, 3f, 4f, 2.5f, 3f, 2.5f, 2.5f, 3f, 3f});
            table.setWidthPercentage(100);
            table.setHeaderRows(1);

            String[] headers = {"SN", "Credit Note", "Date(BS)", "Date(AD)", "Orig Inv", "Customer", "PAN", "Taxable", "Exempt", "VAT", "Total", "Reason"};
            for (String h : headers) {
                table.addCell(createPdfHeaderCell(h));
            }

            int sn = 1;
            if (data.entries() != null) {
                for (Annex9CreditNoteResponse.CreditNoteRow r : data.entries()) {
                    table.addCell(createPdfCell(String.valueOf(sn++), Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(r.creditNoteNumber(), Element.ALIGN_LEFT));
                    table.addCell(createPdfCell(r.returnDateNp(), Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(r.returnDate() != null ? r.returnDate().format(DATE_FMT) : "", Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(r.originalInvoiceNumber(), Element.ALIGN_LEFT));
                    table.addCell(createPdfCell(r.customerName(), Element.ALIGN_LEFT));
                    table.addCell(createPdfCell(r.customerPan(), Element.ALIGN_CENTER));
                    table.addCell(createPdfCell(formatMoney(r.taxableAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(formatMoney(r.exemptAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(formatMoney(r.vatAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(formatMoney(r.totalAmount()), Element.ALIGN_RIGHT));
                    table.addCell(createPdfCell(r.reason(), Element.ALIGN_LEFT));
                }
            }

            PdfPCell totalCell = new PdfPCell(new Phrase("Total", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8)));
            totalCell.setColspan(7);
            totalCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            table.addCell(totalCell);
            table.addCell(createPdfBoldCell(formatMoney(data.totalTaxableAmount()), Element.ALIGN_RIGHT));
            table.addCell(createPdfBoldCell(formatMoney(data.totalExemptAmount()), Element.ALIGN_RIGHT));
            table.addCell(createPdfBoldCell(formatMoney(data.totalVatAmount()), Element.ALIGN_RIGHT));
            table.addCell(createPdfBoldCell(formatMoney(data.grandTotalAmount()), Element.ALIGN_RIGHT));
            table.addCell(createPdfCell("", Element.ALIGN_CENTER));

            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate Annex 9 PDF", ex);
            throw new RuntimeException("PDF export failed: " + ex.getMessage(), ex);
        }
    }

    // =========================================================================
    // ANNEX 10: VAT RETURN
    // =========================================================================

    @Override
    public byte[] exportAnnex10Excel(VatReturnResponse data, String companyName, String companyPan, String fiscalYearCode) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Annex 10 - VAT Return");
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle numStyle = createNumberStyle(wb);
            CellStyle boldNumStyle = createBoldNumberStyle(wb);
            CellStyle sectionHeaderStyle = createSectionHeaderStyle(wb);

            int rowIdx = createTitleBanner(sheet, wb, "Government of Nepal - IRD Annex 10 (VAT Return / मूल्य अभिवृद्धि कर विवरण)",
                    companyName, companyPan, fiscalYearCode, "Month: " + data.nepaliMonth());

            Row hRow = sheet.createRow(rowIdx++);
            Cell c1 = hRow.createCell(0); c1.setCellValue("Particulars"); c1.setCellStyle(headerStyle);
            Cell c2 = hRow.createCell(1); c2.setCellValue("Amount (NPR)"); c2.setCellStyle(headerStyle);

            // Section 1: Sales / Output VAT
            rowIdx = addSectionRow(sheet, rowIdx++, "1. Sales / Output VAT Details", sectionHeaderStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Total Sales", data.totalSales(), numStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Less: Tax Exempt Sales", data.taxExemptSales(), numStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Less: Zero-Rated Exports", data.zeroRatedExports(), numStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Taxable Sales Amount", data.taxableSales(), boldNumStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Gross Output VAT Collected (13%)", data.outputVatCollected(), numStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Less: Sales Return VAT", data.lessSalesReturnVat(), numStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Net Output VAT Payable (A)", data.netOutputVatPayable(), boldNumStyle);

            // Section 2: Purchase / Input VAT
            rowIdx = addSectionRow(sheet, rowIdx++, "2. Purchases / Input VAT Details", sectionHeaderStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Total Local Purchases", data.totalLocalPurchases(), numStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Less: Tax Exempt Purchases", data.taxExemptPurchases(), numStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Taxable Local Purchases", data.taxableLocalPurchases(), numStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Import Purchases (Taxable)", data.importPurchasesTaxable(), numStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Capital Goods Purchases", data.capitalGoodsPurchases(), numStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Total Eligible Input VAT Claimed", data.totalEligibleInputVat(), numStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Less: Purchase Return VAT", data.lessPurchaseReturnVat(), numStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Net Eligible Input VAT (B)", data.netEligibleInputVat(), boldNumStyle);

            // Section 3: Tax Determination
            rowIdx = addSectionRow(sheet, rowIdx++, "3. Tax Determination / Settlement", sectionHeaderStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Previous Month Credit Brought Forward (C)", data.previousMonthCreditBroughtForward(), numStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Net VAT Payable to Government (A - B - C)", data.netVatPayableToGoN(), boldNumStyle);
            rowIdx = addDataRow(sheet, rowIdx++, "Net VAT Credit Carried Forward to Next Month", data.netVatCarriedForward(), boldNumStyle);

            sheet.setColumnWidth(0, 45 * 256);
            sheet.setColumnWidth(1, 20 * 256);

            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate Annex 10 Excel", ex);
            throw new RuntimeException("Excel export failed: " + ex.getMessage(), ex);
        }
    }

    @Override
    public byte[] exportAnnex10Pdf(VatReturnResponse data, String companyName, String companyPan, String fiscalYearCode) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 25, 25, 25, 25);
            PdfWriter.getInstance(doc, out);
            doc.open();

            addPdfHeader(doc, "Government of Nepal - IRD Annex 10 (VAT Return)",
                    companyName, companyPan, fiscalYearCode, "Month: " + data.nepaliMonth());

            PdfPTable table = new PdfPTable(new float[]{7f, 3f});
            table.setWidthPercentage(100);

            // Section 1
            addPdfSectionHeader(table, "1. Sales / Output VAT Details");
            addPdfRow(table, "Total Sales", formatMoney(data.totalSales()), false);
            addPdfRow(table, "Less: Tax Exempt Sales", formatMoney(data.taxExemptSales()), false);
            addPdfRow(table, "Less: Zero-Rated Exports", formatMoney(data.zeroRatedExports()), false);
            addPdfRow(table, "Taxable Sales Amount", formatMoney(data.taxableSales()), true);
            addPdfRow(table, "Gross Output VAT Collected (13%)", formatMoney(data.outputVatCollected()), false);
            addPdfRow(table, "Less: Sales Return VAT", formatMoney(data.lessSalesReturnVat()), false);
            addPdfRow(table, "Net Output VAT Payable (A)", formatMoney(data.netOutputVatPayable()), true);

            // Section 2
            addPdfSectionHeader(table, "2. Purchases / Input VAT Details");
            addPdfRow(table, "Total Local Purchases", formatMoney(data.totalLocalPurchases()), false);
            addPdfRow(table, "Less: Tax Exempt Purchases", formatMoney(data.taxExemptPurchases()), false);
            addPdfRow(table, "Taxable Local Purchases", formatMoney(data.taxableLocalPurchases()), false);
            addPdfRow(table, "Import Purchases (Taxable)", formatMoney(data.importPurchasesTaxable()), false);
            addPdfRow(table, "Capital Goods Purchases", formatMoney(data.capitalGoodsPurchases()), false);
            addPdfRow(table, "Total Eligible Input VAT Claimed", formatMoney(data.totalEligibleInputVat()), false);
            addPdfRow(table, "Less: Purchase Return VAT", formatMoney(data.lessPurchaseReturnVat()), false);
            addPdfRow(table, "Net Eligible Input VAT (B)", formatMoney(data.netEligibleInputVat()), true);

            // Section 3
            addPdfSectionHeader(table, "3. Tax Determination / Settlement");
            addPdfRow(table, "Previous Month Credit Brought Forward (C)", formatMoney(data.previousMonthCreditBroughtForward()), false);
            addPdfRow(table, "Net VAT Payable to Government (A - B - C)", formatMoney(data.netVatPayableToGoN()), true);
            addPdfRow(table, "Net VAT Credit Carried Forward to Next Month", formatMoney(data.netVatCarriedForward()), true);

            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate Annex 10 PDF", ex);
            throw new RuntimeException("PDF export failed: " + ex.getMessage(), ex);
        }
    }

    // =========================================================================
    // VAT SUMMARY BY BS MONTH
    // =========================================================================

    @Override
    public byte[] exportVatSummaryExcel(VatSummaryReportResponse data) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("VAT Summary (BS Month)");
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle numStyle = createNumberStyle(wb);
            CellStyle boldNumStyle = createBoldNumberStyle(wb);

            CellStyle boldTextStyle = wb.createCellStyle();
            org.apache.poi.ss.usermodel.Font boldFont = wb.createFont();
            boldFont.setBold(true);
            boldTextStyle.setFont(boldFont);

            int rowIdx = createTitleBanner(
                    sheet,
                    wb,
                    "VAT Summary by BS Month (IRD Fiscal Rollup)",
                    data.companyName(),
                    data.panNumber(),
                    data.fiscalYearCode(),
                    data.periodRangeBs());

            Row header = sheet.createRow(rowIdx++);
            String[] cols = {
                    "MONTH (BS)",
                    "TOTAL SALES",
                    "TAXABLE SALES",
                    "OUTPUT VAT",
                    "TOTAL PURCHASES",
                    "TAXABLE PURCHASES",
                    "INPUT VAT",
                    "VAT PAYABLE (+) / REFUNDABLE (-)"
            };
            for (int i = 0; i < cols.length; i++) {
                Cell c = header.createCell(i);
                c.setCellValue(cols[i]);
                c.setCellStyle(headerStyle);
            }

            if (data.months() != null) {
                for (VatSummaryReportResponse.VatMonthlySummaryRow r : data.months()) {
                    Row row = sheet.createRow(rowIdx++);
                    row.createCell(0).setCellValue(r.monthBs() != null ? r.monthBs() : "");
                    setNumCell(row, 1, r.totalSales(), numStyle);
                    setNumCell(row, 2, r.taxableSales(), numStyle);
                    setNumCell(row, 3, r.outputVat(), numStyle);
                    setNumCell(row, 4, r.totalPurchases(), numStyle);
                    setNumCell(row, 5, r.taxablePurchases(), numStyle);
                    setNumCell(row, 6, r.inputVat(), numStyle);
                    setNumCell(row, 7, r.netVatPayable(), numStyle);
                }
            }

            VatSummaryReportResponse.VatSummaryTotals totals = data.totals();
            if (totals != null) {
                Row totalRow = sheet.createRow(rowIdx++);
                Cell labelCell = totalRow.createCell(0);
                labelCell.setCellValue("Total");
                labelCell.setCellStyle(boldTextStyle);
                setNumCell(totalRow, 1, totals.totalSales(), boldNumStyle);
                setNumCell(totalRow, 2, totals.taxableSales(), boldNumStyle);
                setNumCell(totalRow, 3, totals.outputVat(), boldNumStyle);
                setNumCell(totalRow, 4, totals.totalPurchases(), boldNumStyle);
                setNumCell(totalRow, 5, totals.taxablePurchases(), boldNumStyle);
                setNumCell(totalRow, 6, totals.inputVat(), boldNumStyle);
                setNumCell(totalRow, 7, totals.netVatPayable(), boldNumStyle);
            }

            rowIdx++;
            Row noteRow = sheet.createRow(rowIdx);
            noteRow.createCell(0).setCellValue(
                    "Note: Positive net VAT is payable to IRD by the 25th of the following month. Negative is carried forward as credit.");

            sheet.setColumnWidth(0, 24 * 256);
            for (int i = 1; i < cols.length - 1; i++) {
                sheet.setColumnWidth(i, 18 * 256);
            }
            sheet.setColumnWidth(cols.length - 1, 28 * 256);

            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate VAT Summary Excel export", ex);
            throw new RuntimeException("Excel export failed: " + ex.getMessage(), ex);
        }
    }

    // =========================================================================
    // HELPER METHODS
    // =========================================================================

    private int createTitleBanner(Sheet sheet, Workbook wb, String title, String compName, String pan, String fy, String month) {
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
        r2.createCell(0).setCellValue("Fiscal Year: " + (fy != null ? fy : "N/A") + "  |  Period: " + (month != null ? month : "N/A"));

        rowIdx++; // blank line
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

    private void addPdfHeader(Document doc, String title, String compName, String pan, String fy, String month) throws DocumentException {
        com.lowagie.text.Font titleFont = devanagariBold(14, Color.BLACK);
        Paragraph pTitle = new Paragraph(title, titleFont);
        pTitle.setAlignment(Element.ALIGN_CENTER);
        doc.add(pTitle);

        com.lowagie.text.Font subFont = devanagariFont(10, com.lowagie.text.Font.NORMAL, Color.DARK_GRAY);
        String sub = "Company: " + (compName != null ? compName : "N/A") + "  |  PAN: " + (pan != null ? pan : "N/A")
                + "  |  FY: " + (fy != null ? fy : "N/A") + "  |  Period: " + (month != null ? month : "N/A");
        Paragraph pSub = new Paragraph(sub, subFont);
        pSub.setAlignment(Element.ALIGN_CENTER);
        pSub.setSpacingAfter(12);
        doc.add(pSub);
    }

    private PdfPCell createPdfHeaderCell(String text) {
        com.lowagie.text.Font font = devanagariBold(8, Color.WHITE);
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(new Color(41, 128, 185));
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPadding(4);
        return cell;
    }

    private PdfPCell createPdfCell(String text, int align) {
        com.lowagie.text.Font font = devanagariFont(7.5f, com.lowagie.text.Font.NORMAL, Color.BLACK);
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "", font));
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPadding(3);
        return cell;
    }

    private PdfPCell createPdfBoldCell(String text, int align) {
        com.lowagie.text.Font font = devanagariBold(8, Color.BLACK);
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "", font));
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPadding(3);
        return cell;
    }

    private void addPdfSectionHeader(PdfPTable table, String section) {
        com.lowagie.text.Font font = devanagariBold(9, Color.DARK_GRAY);
        PdfPCell cell = new PdfPCell(new Phrase(section, font));
        cell.setColspan(2);
        cell.setBackgroundColor(new Color(240, 240, 240));
        cell.setPadding(5);
        table.addCell(cell);
    }

    private void addPdfRow(PdfPTable table, String label, String amount, boolean bold) {
        com.lowagie.text.Font font = bold
                ? devanagariBold(8.5f, Color.BLACK)
                : devanagariFont(8, com.lowagie.text.Font.NORMAL, Color.BLACK);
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

    // =========================================================================
    // CSV EXPORT HELPER (shared across all annex reports)
    // =========================================================================

    /**
     * Builds a UTF-8 CSV byte array with BOM so Excel renders Nepali/Devanagari text correctly.
     *
     * @param headers column headers
     * @param rows    each row as an array of cell values
     * @return CSV bytes prefixed with UTF-8 BOM (\uFEFF)
     */
    public byte[] exportToCsv(String[] headers, String[][] rows) {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // UTF-8 BOM for Excel compatibility

        // Header row
        for (int i = 0; i < headers.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(escapeCsv(headers[i]));
        }
        sb.append('\n');

        // Data rows
        if (rows != null) {
            for (String[] row : rows) {
                for (int i = 0; i < row.length; i++) {
                    if (i > 0) sb.append(',');
                    sb.append(escapeCsv(row[i] != null ? row[i] : ""));
                }
                sb.append('\n');
            }
        }

        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private String escapeCsv(String value) {
        boolean needsQuotes = value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r");
        if (!needsQuotes) return value;
        StringBuilder sb = new StringBuilder();
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '"') sb.append("\"\"");
            else sb.append(c);
        }
        sb.append('"');
        return sb.toString();
    }
}
