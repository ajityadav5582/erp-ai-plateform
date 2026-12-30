package com.erp.business.finance.asset;

import com.erp.business.finance.asset.dto.Annex5PoolRowResponse;
import com.erp.business.finance.asset.dto.Annex5ScheduleResponse;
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
public class FixedAssetExportService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public byte[] exportAnnex5Excel(Annex5ScheduleResponse report) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Annex 5 Tax Depreciation");
            CellStyle titleStyle = createTitleStyle(wb);
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle numStyle = createNumberStyle(wb);
            CellStyle boldNumStyle = createBoldNumberStyle(wb);

            int rowIdx = 0;
            Row titleRow = sheet.createRow(rowIdx++);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue("Nepal Income Tax Act 2058 - Schedule 2 / Annex 5 Tax Depreciation");
            titleCell.setCellStyle(titleStyle);

            Row metaRow = sheet.createRow(rowIdx++);
            metaRow.createCell(0).setCellValue(
                    safe(report.companyName()) + " (PAN: " + safe(report.companyPan()) + ")"
                            + (report.fiscalYearCode() != null ? " | FY " + report.fiscalYearCode() : "")
                            + " | Period: " + fmt(report.fromDate()) + " to " + fmt(report.toDate()));
            rowIdx++;

            String[] cols = {
                    "Pool", "Description", "Rate %", "Opening WDV",
                    "Additions (100%)", "Additions (2/3)", "Additions (1/3)", "Absorbed Additions",
                    "Disposals", "Dep. Base", "Eligible Depreciation", "Unabsorbed Additions", "Closing WDV"
            };
            Row header = sheet.createRow(rowIdx++);
            for (int i = 0; i < cols.length; i++) {
                Cell c = header.createCell(i);
                c.setCellValue(cols[i]);
                c.setCellStyle(headerStyle);
            }

            if (report.pools() != null) {
                for (Annex5PoolRowResponse p : report.pools()) {
                    Row row = sheet.createRow(rowIdx++);
                    row.createCell(0).setCellValue(p.pool() != null ? p.pool().name() : "");
                    row.createCell(1).setCellValue(safe(p.poolDescription()));
                    setNumCell(row, 2, p.ratePercent(), numStyle);
                    setNumCell(row, 3, p.openingWdv(), numStyle);
                    setNumCell(row, 4, p.additionsFullTerm(), numStyle);
                    setNumCell(row, 5, p.additionsTwoThirds(), numStyle);
                    setNumCell(row, 6, p.additionsOneThird(), numStyle);
                    setNumCell(row, 7, p.absorbedAdditions(), numStyle);
                    setNumCell(row, 8, p.disposals(), numStyle);
                    setNumCell(row, 9, p.depreciationBase(), numStyle);
                    setNumCell(row, 10, p.eligibleDepreciation(), numStyle);
                    setNumCell(row, 11, p.unabsorbedAdditions(), numStyle);
                    setNumCell(row, 12, p.closingWdv(), numStyle);
                }
            }

            Row totalRow = sheet.createRow(rowIdx);
            Cell totalLabel = totalRow.createCell(0);
            totalLabel.setCellValue("Total");
            totalLabel.setCellStyle(boldNumStyle);
            setNumCell(totalRow, 3, report.totalOpeningWdv(), boldNumStyle);
            setNumCell(totalRow, 7, report.totalAbsorbedAdditions(), boldNumStyle);
            setNumCell(totalRow, 8, report.totalDisposals(), boldNumStyle);
            setNumCell(totalRow, 9, report.totalDepreciationBase(), boldNumStyle);
            setNumCell(totalRow, 10, report.totalEligibleDepreciation(), boldNumStyle);
            setNumCell(totalRow, 11, report.totalUnabsorbedAdditions(), boldNumStyle);
            setNumCell(totalRow, 12, report.totalClosingWdv(), boldNumStyle);

            for (int i = 0; i < cols.length; i++) {
                sheet.autoSizeColumn(i);
            }

            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new RuntimeException("Failed to export Annex 5 Excel: " + ex.getMessage(), ex);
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
