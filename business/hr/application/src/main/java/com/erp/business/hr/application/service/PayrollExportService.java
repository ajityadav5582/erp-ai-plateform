package com.erp.business.hr.application.service;

import com.erp.business.hr.application.model.EmployeeModels.EmployeeDto;
import com.erp.business.hr.application.model.HrEnums.PayrollItemPaymentStatus;
import com.erp.business.hr.application.model.HrEnums.PayrollRunStatus;
import com.erp.business.hr.application.model.PayrollExportModels.PayrollExportDataset;
import com.erp.business.hr.application.model.PayrollExportModels.PayrollExportRow;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunDto;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunItemDto;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunItemLineDto;
import com.erp.business.hr.application.port.out.HrEmployeePort;
import com.erp.business.hr.application.port.out.PayrollRunPort;
import com.erp.business.hr.domain.exception.HrConflictException;
import com.erp.business.hr.domain.exception.HrResourceNotFoundException;
import com.erp.business.hr.domain.payroll.ComponentType;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.nepali.date.BsCalendarData;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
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
import lombok.RequiredArgsConstructor;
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
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.erp.business.hr.interfaces.security.HrPermissions.MODULE_HR;
import static com.erp.business.hr.interfaces.security.HrPermissions.PAYROLL_VIEW;

@Service
@RequiredArgsConstructor
@RequiresModule(MODULE_HR)
@Transactional(readOnly = true)
public class PayrollExportService {

    private static final ZoneId KTM_ZONE = ZoneId.of("Asia/Kathmandu");
    private static final DateTimeFormatter AD_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final Set<String> STATUTORY_DEDUCTION_CODES = Set.of(
            "UNPAID_LEAVE", "SSF_EMP", "EPF_EMP", "CIT", "LOAN_EMI", "SST", "TDS"
    );

    private final PayrollRunPort runPort;
    private final HrEmployeePort employeePort;
    private final CompanyRepository companyRepository;
    private final BranchRepository branchRepository;
    private final BusinessContextAccessor context;
    private final BranchScopeGuard branchScopeGuard;

    @RequiresPermission(PAYROLL_VIEW)
    public byte[] exportSinglePayslipPdf(Long runId, Long itemId) {
        PayrollExportDataset dataset = loadDataset(runId);
        PayrollExportRow target = dataset.rows().stream()
                .filter(r -> itemId.equals(r.item().id()))
                .findFirst()
                .orElseThrow(() -> new HrResourceNotFoundException("Payroll run item", itemId));
        return renderPayslipsPdf(dataset, List.of(target));
    }

    @RequiresPermission(PAYROLL_VIEW)
    public byte[] exportAllPayslipsPdf(Long runId) {
        PayrollExportDataset dataset = loadDataset(runId);
        return renderPayslipsPdf(dataset, dataset.rows());
    }

    @RequiresPermission(PAYROLL_VIEW)
    public byte[] exportSalarySheetExcel(Long runId) {
        PayrollExportDataset dataset = loadDataset(runId);
        return renderSalarySheetExcel(dataset);
    }

    @RequiresPermission(PAYROLL_VIEW)
    public byte[] exportEtdsCsv(Long runId) {
        PayrollExportDataset dataset = loadDataset(runId);
        return renderEtdsCsv(dataset);
    }

    @RequiresPermission(PAYROLL_VIEW)
    public byte[] exportSsfExcel(Long runId) {
        PayrollExportDataset dataset = loadDataset(runId);
        return renderSsfExcel(dataset);
    }

    @RequiresPermission(PAYROLL_VIEW)
    public byte[] exportBankTransferExcel(Long runId) {
        PayrollExportDataset dataset = loadDataset(runId);
        return renderBankTransferExcel(dataset);
    }

    @RequiresPermission(PAYROLL_VIEW)
    public String resolveRunFilePrefix(Long runId) {
        PayrollRunDto run = loadScopedRun(runId);
        return safeSlug(run.runNumber() != null ? run.runNumber() : "payroll-" + runId);
    }

    public PayrollExportDataset loadDataset(Long runId) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        PayrollRunDto run = loadScopedRun(runId);
        if (run.status() == PayrollRunStatus.DRAFT || run.status() == PayrollRunStatus.CANCELLED) {
            throw new HrConflictException("Payroll exports require a calculated, approved, or disbursed run; status=" + run.status());
        }

        List<PayrollRunItemDto> items = runPort.listRunItems(tenantId, companyId, runId);
        if (items.isEmpty()) {
            throw new HrConflictException("Payroll run " + run.runNumber() + " has no calculated employee items");
        }

        Map<Long, EmployeeDto> employeeMap = employeePort
                .searchEmployees(tenantId, companyId, null, null, null, null)
                .stream()
                .collect(Collectors.toMap(EmployeeDto::id, Function.identity(), (a, b) -> a));

        Company company = companyRepository.findByTenantIdAndId(tenantId, companyId).orElse(null);
        String companyName = company != null
                ? firstNonBlank(company.getLegalName(), company.getCompanyName(), "Company")
                : "Company";
        String companyPan = company != null ? safe(company.getPanNumber()) : "";
        String companyAddress = company != null
                ? firstNonBlank(company.getAddress(), company.getCity(), "")
                : "";

        String branchName = "All Branches / Company-wide";
        if (run.branchId() != null) {
            Branch branch = branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, run.branchId()).orElse(null);
            branchName = branch != null ? firstNonBlank(branch.getBranchName(), "Branch #" + run.branchId()) : "Branch #" + run.branchId();
        }

        LocalDate periodStartAd = resolveBsMonthStartAd(run.bsYear(), run.bsMonth());
        LocalDate periodEndAd = resolveBsMonthEndAd(run.bsYear(), run.bsMonth());
        String bsMonthName = resolveBsMonthName(run.bsMonth());
        String periodLabelBs = bsMonthName + " " + run.bsYear() + " BS";
        String periodLabelAd = periodStartAd.format(AD_FMT) + " to " + periodEndAd.format(AD_FMT);
        String defaultRemarks = run.runNumber() + " - " + run.bsYear() + "/" + String.format("%02d", run.bsMonth());

        List<PayrollExportRow> rows = new ArrayList<>(items.size());
        for (PayrollRunItemDto item : items) {
            EmployeeDto emp = employeeMap.get(item.employeeId());
            if (emp == null) {
                emp = employeePort.findById(tenantId, companyId, item.employeeId()).orElse(null);
            }
            BigDecimal basicSalary = resolveBasicSalary(item, emp);
            BigDecimal allowancesTotal = resolveAllowancesTotal(item);
            BigDecimal customDeductionsTotal = resolveCustomDeductionsTotal(item);
            LocalDate paymentDateAd = resolvePaymentDateAd(item.paidAt(), run, periodEndAd);
            String paymentDateNp = formatBsDate(paymentDateAd);

            rows.add(new PayrollExportRow(
                    item,
                    emp,
                    basicSalary,
                    allowancesTotal,
                    customDeductionsTotal,
                    paymentDateAd,
                    paymentDateNp,
                    defaultRemarks
            ));
        }

        return new PayrollExportDataset(
                companyName,
                companyPan,
                companyAddress,
                branchName,
                run,
                periodStartAd,
                periodEndAd,
                periodLabelBs,
                periodLabelAd,
                rows
        );
    }

    byte[] renderPayslipsPdf(PayrollExportDataset dataset, List<PayrollExportRow> rows) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 32, 32, 28, 28);
            PdfWriter.getInstance(doc, out);
            doc.open();

            var titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, new Color(15, 23, 42));
            var subTitleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, new Color(51, 65, 85));
            var labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, new Color(71, 85, 105));
            var valueFont = FontFactory.getFont(FontFactory.HELVETICA, 8.5f, new Color(15, 23, 42));
            var headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, Color.WHITE);
            var totalFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9.5f, new Color(15, 23, 42));

            for (int idx = 0; idx < rows.size(); idx++) {
                if (idx > 0) {
                    doc.newPage();
                }
                PayrollExportRow row = rows.get(idx);
                PayrollRunItemDto item = row.item();
                EmployeeDto emp = row.employee();

                Paragraph companyHeader = new Paragraph(dataset.companyName(), titleFont);
                companyHeader.setAlignment(Element.ALIGN_CENTER);
                doc.add(companyHeader);

                String metaLine = (!dataset.companyAddress().isBlank() ? dataset.companyAddress() + " · " : "")
                        + (!dataset.companyPan().isBlank() ? "PAN: " + dataset.companyPan() + " · " : "")
                        + "Branch: " + dataset.branchName();
                Paragraph companyMeta = new Paragraph(metaLine, valueFont);
                companyMeta.setAlignment(Element.ALIGN_CENTER);
                doc.add(companyMeta);

                Paragraph docTitle = new Paragraph("PAYSLIP / SALARY SLIP — " + dataset.periodLabelBs(), subTitleFont);
                docTitle.setAlignment(Element.ALIGN_CENTER);
                docTitle.setSpacingBefore(4);
                docTitle.setSpacingAfter(8);
                doc.add(docTitle);

                // Employee & Period Metadata Grid
                PdfPTable infoTable = new PdfPTable(4);
                infoTable.setWidthPercentage(100);
                infoTable.setWidths(new float[]{1.2f, 1.8f, 1.2f, 1.8f});
                addMetaCell(infoTable, "Employee Code", safe(item.employeeCode()), labelFont, valueFont);
                addMetaCell(infoTable, "Pay Run #", safe(dataset.run().runNumber()), labelFont, valueFont);
                addMetaCell(infoTable, "Employee Name", safe(item.employeeName()), labelFont, valueFont);
                addMetaCell(infoTable, "Pay Period (AD)", dataset.periodLabelAd(), labelFont, valueFont);
                addMetaCell(infoTable, "Department", emp != null ? dashIfBlank(emp.department()) : "—", labelFont, valueFont);
                addMetaCell(infoTable, "Payment Date", row.paymentDateNp() + " (" + row.paymentDateAd().format(AD_FMT) + ")", labelFont, valueFont);
                addMetaCell(infoTable, "Designation", emp != null ? dashIfBlank(emp.designation()) : "—", labelFont, valueFont);
                addMetaCell(infoTable, "Payment Status", item.paymentStatus() != null ? item.paymentStatus().name() : "PENDING", labelFont, valueFont);
                addMetaCell(infoTable, "PAN No.", emp != null ? dashIfBlank(emp.panNo()) : "—", labelFont, valueFont);
                addMetaCell(infoTable, "Bank Name", emp != null ? dashIfBlank(emp.bankName()) : "—", labelFont, valueFont);
                addMetaCell(infoTable, "SSF / EPF No.", formatSsfEpf(emp), labelFont, valueFont);
                addMetaCell(infoTable, "Bank A/C No.", emp != null ? dashIfBlank(emp.bankAccountNo()) : "—", labelFont, valueFont);
                infoTable.setSpacingAfter(10);
                doc.add(infoTable);

                // Side-by-side Earnings & Deductions tables
                List<PayrollRunItemLineDto> earnings = filterLines(item, ComponentType.EARNING);
                List<PayrollRunItemLineDto> deductions = filterLines(item, ComponentType.DEDUCTION);
                int maxRows = Math.max(1, Math.max(earnings.size(), deductions.size()));

                PdfPTable breakdownTable = new PdfPTable(4);
                breakdownTable.setWidthPercentage(100);
                breakdownTable.setWidths(new float[]{2.5f, 1.3f, 2.5f, 1.3f});
                addPdfHeaderCell(breakdownTable, "Earnings", headerFont, Element.ALIGN_LEFT);
                addPdfHeaderCell(breakdownTable, "Amount (NPR)", headerFont, Element.ALIGN_RIGHT);
                addPdfHeaderCell(breakdownTable, "Deductions", headerFont, Element.ALIGN_LEFT);
                addPdfHeaderCell(breakdownTable, "Amount (NPR)", headerFont, Element.ALIGN_RIGHT);

                for (int r = 0; r < maxRows; r++) {
                    if (r < earnings.size()) {
                        PayrollRunItemLineDto e = earnings.get(r);
                        addPdfCell(breakdownTable, safe(e.componentName()), valueFont, Element.ALIGN_LEFT);
                        addPdfCell(breakdownTable, fmtMoney(e.amount()), valueFont, Element.ALIGN_RIGHT);
                    } else {
                        addPdfCell(breakdownTable, "", valueFont, Element.ALIGN_LEFT);
                        addPdfCell(breakdownTable, "", valueFont, Element.ALIGN_RIGHT);
                    }

                    if (r < deductions.size()) {
                        PayrollRunItemLineDto d = deductions.get(r);
                        addPdfCell(breakdownTable, safe(d.componentName()), valueFont, Element.ALIGN_LEFT);
                        addPdfCell(breakdownTable, fmtMoney(d.amount()), valueFont, Element.ALIGN_RIGHT);
                    } else {
                        addPdfCell(breakdownTable, "", valueFont, Element.ALIGN_LEFT);
                        addPdfCell(breakdownTable, "", valueFont, Element.ALIGN_RIGHT);
                    }
                }

                BigDecimal totalDeductions = nonNeg(item.grossPay()).subtract(nonNeg(item.netPay())).max(ZERO);
                addPdfTotalCell(breakdownTable, "Gross Earnings", totalFont, Element.ALIGN_LEFT);
                addPdfTotalCell(breakdownTable, fmtMoney(item.grossPay()), totalFont, Element.ALIGN_RIGHT);
                addPdfTotalCell(breakdownTable, "Total Deductions", totalFont, Element.ALIGN_LEFT);
                addPdfTotalCell(breakdownTable, fmtMoney(totalDeductions), totalFont, Element.ALIGN_RIGHT);
                breakdownTable.setSpacingAfter(10);
                doc.add(breakdownTable);

                // Net Pay & Employer Contribution Summary Box
                PdfPTable summaryTable = new PdfPTable(2);
                summaryTable.setWidthPercentage(100);
                summaryTable.setWidths(new float[]{1.5f, 1.5f});
                addMetaCell(summaryTable, "Employer SSF Contribution", "NPR " + fmtMoney(item.ssfEmployer()), labelFont, valueFont);
                addMetaCell(summaryTable, "Employer EPF Contribution", "NPR " + fmtMoney(item.epfEmployer()), labelFont, valueFont);
                addMetaCell(summaryTable, "Annualized Taxable Income", "NPR " + fmtMoney(item.taxableAnnualIncome()), labelFont, valueFont);
                addMetaCell(summaryTable, "NET SALARY PAYABLE", "NPR " + fmtMoney(item.netPay()), totalFont, totalFont);
                summaryTable.setSpacingAfter(22);
                doc.add(summaryTable);

                // Signature Lines
                PdfPTable sigTable = new PdfPTable(3);
                sigTable.setWidthPercentage(100);
                addSignatureCell(sigTable, "Prepared By", valueFont);
                addSignatureCell(sigTable, "Approved By", valueFont);
                addSignatureCell(sigTable, "Employee Signature", valueFont);
                doc.add(sigTable);
            }

            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new RuntimeException("Failed to generate payslip PDF: " + ex.getMessage(), ex);
        }
    }

    byte[] renderSalarySheetExcel(PayrollExportDataset dataset) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Salary Sheet");
            CellStyle titleStyle = createTitleStyle(wb);
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle numStyle = createNumberStyle(wb);
            CellStyle boldNumStyle = createBoldNumberStyle(wb);

            int rowIdx = 0;
            Row titleRow = sheet.createRow(rowIdx++);
            Cell tCell = titleRow.createCell(0);
            tCell.setCellValue(dataset.companyName() + " — Monthly Salary Sheet (" + dataset.periodLabelBs() + ")");
            tCell.setCellStyle(titleStyle);

            Row subRow = sheet.createRow(rowIdx++);
            subRow.createCell(0).setCellValue("Run: " + dataset.run().runNumber()
                    + " | Branch: " + dataset.branchName()
                    + (!dataset.companyPan().isBlank() ? " | PAN: " + dataset.companyPan() : "")
                    + " | Period: " + dataset.periodLabelAd());
            rowIdx++;

            String[] cols = {
                    "Emp Code", "Employee Name", "Department", "Designation",
                    "Basic Salary", "Allowances", "Overtime", "Unpaid Leave", "Gross Pay",
                    "SSF (Emp)", "SSF (Er)", "EPF (Emp)", "EPF (Er)", "CIT",
                    "SST (1%)", "Salary TDS", "Loan EMI", "Other Ded.", "Net Pay", "Payment Status"
            };
            Row header = sheet.createRow(rowIdx++);
            for (int i = 0; i < cols.length; i++) {
                Cell c = header.createCell(i);
                c.setCellValue(cols[i]);
                c.setCellStyle(headerStyle);
            }

            int dataStartRow = rowIdx + 1; // 1-based for Excel SUM
            for (PayrollExportRow exportRow : dataset.rows()) {
                PayrollRunItemDto item = exportRow.item();
                EmployeeDto emp = exportRow.employee();
                Row r = sheet.createRow(rowIdx++);
                r.createCell(0).setCellValue(safe(item.employeeCode()));
                r.createCell(1).setCellValue(safe(item.employeeName()));
                r.createCell(2).setCellValue(emp != null ? safe(emp.department()) : "");
                r.createCell(3).setCellValue(emp != null ? safe(emp.designation()) : "");
                setNumCell(r, 4, exportRow.basicSalary(), numStyle);
                setNumCell(r, 5, exportRow.allowancesTotal(), numStyle);
                setNumCell(r, 6, item.overtimePay(), numStyle);
                setNumCell(r, 7, item.unpaidLeaveDeduction(), numStyle);
                setNumCell(r, 8, item.grossPay(), numStyle);
                setNumCell(r, 9, item.ssfEmployee(), numStyle);
                setNumCell(r, 10, item.ssfEmployer(), numStyle);
                setNumCell(r, 11, item.epfEmployee(), numStyle);
                setNumCell(r, 12, item.epfEmployer(), numStyle);
                setNumCell(r, 13, item.citDeduction(), numStyle);
                setNumCell(r, 14, item.monthlySst(), numStyle);
                setNumCell(r, 15, item.monthlyTds(), numStyle);
                setNumCell(r, 16, item.loanDeduction(), numStyle);
                setNumCell(r, 17, exportRow.customDeductionsTotal(), numStyle);
                setNumCell(r, 18, item.netPay(), numStyle);
                r.createCell(19).setCellValue(item.paymentStatus() != null ? item.paymentStatus().name() : "PENDING");
            }

            int dataEndRow = rowIdx;
            Row totalRow = sheet.createRow(rowIdx);
            Cell totalLabel = totalRow.createCell(0);
            totalLabel.setCellValue("TOTAL");
            totalLabel.setCellStyle(boldNumStyle);
            for (int col = 4; col <= 18; col++) {
                String colLetter = excelColLetter(col);
                Cell sumCell = totalRow.createCell(col);
                sumCell.setCellFormula("SUM(" + colLetter + dataStartRow + ":" + colLetter + dataEndRow + ")");
                sumCell.setCellStyle(boldNumStyle);
            }

            for (int i = 0; i < cols.length; i++) {
                sheet.autoSizeColumn(i);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new RuntimeException("Failed to export monthly salary sheet Excel: " + ex.getMessage(), ex);
        }
    }

    byte[] renderEtdsCsv(PayrollExportDataset dataset) {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // UTF-8 BOM for Excel Devanagari compatibility
        String[] headers = {
                "S.N.", "Employee PAN", "Employee Code", "Employee Name",
                "Payment Date (BS)", "Payment Date (AD)", "TDS Heading",
                "Gross / Taxable Amount (NPR)", "SST 1% (NPR)", "Salary TDS (NPR)",
                "Total Withheld (NPR)", "Run Number"
        };
        appendCsvRow(sb, headers);

        int sn = 1;
        for (PayrollExportRow exportRow : dataset.rows()) {
            PayrollRunItemDto item = exportRow.item();
            BigDecimal sst = scale2(item.monthlySst());
            BigDecimal tds = scale2(item.monthlyTds());
            if (sst.add(tds).signum() <= 0) {
                continue;
            }
            EmployeeDto emp = exportRow.employee();
            String pan = emp != null && emp.panNo() != null ? emp.panNo().trim() : "";
            String bsDate = exportRow.paymentDateNp();
            String adDate = exportRow.paymentDateAd().format(AD_FMT);
            String grossStr = scale2(item.grossPay()).toPlainString();

            if (sst.signum() > 0) {
                appendCsvRow(sb, new String[]{
                        String.valueOf(sn++),
                        pan,
                        safe(item.employeeCode()),
                        safe(item.employeeName()),
                        bsDate,
                        adDate,
                        "SEC_87_SST",
                        tds.signum() > 0 ? "0.00" : grossStr,
                        sst.toPlainString(),
                        "0.00",
                        sst.toPlainString(),
                        safe(dataset.run().runNumber())
                });
            }
            if (tds.signum() > 0) {
                appendCsvRow(sb, new String[]{
                        String.valueOf(sn++),
                        pan,
                        safe(item.employeeCode()),
                        safe(item.employeeName()),
                        bsDate,
                        adDate,
                        "SEC_87_SALARY",
                        grossStr,
                        "0.00",
                        tds.toPlainString(),
                        tds.toPlainString(),
                        safe(dataset.run().runNumber())
                });
            }
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    byte[] renderSsfExcel(PayrollExportDataset dataset) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("SSF Upload");
            CellStyle titleStyle = createTitleStyle(wb);
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle numStyle = createNumberStyle(wb);
            CellStyle boldNumStyle = createBoldNumberStyle(wb);

            int rowIdx = 0;
            Row titleRow = sheet.createRow(rowIdx++);
            Cell tCell = titleRow.createCell(0);
            tCell.setCellValue(dataset.companyName() + " — SSF Contribution Upload (" + dataset.periodLabelBs() + ")");
            tCell.setCellStyle(titleStyle);

            Row subRow = sheet.createRow(rowIdx++);
            subRow.createCell(0).setCellValue("Run: " + dataset.run().runNumber() + " | Branch: " + dataset.branchName());
            rowIdx++;

            String[] cols = {
                    "SSF No.", "Employee Code", "Employee Name",
                    "Basic / SSF-Base Salary", "Employee SSF (11%)", "Employer SSF (20%)", "Total SSF (31%)",
                    "BS Year", "BS Month"
            };
            Row header = sheet.createRow(rowIdx++);
            for (int i = 0; i < cols.length; i++) {
                Cell c = header.createCell(i);
                c.setCellValue(cols[i]);
                c.setCellStyle(headerStyle);
            }

            BigDecimal totalBasic = ZERO;
            BigDecimal totalEmpSsf = ZERO;
            BigDecimal totalErSsf = ZERO;
            BigDecimal totalCombinedSsf = ZERO;

            for (PayrollExportRow exportRow : dataset.rows()) {
                PayrollRunItemDto item = exportRow.item();
                BigDecimal empSsf = scale2(item.ssfEmployee());
                BigDecimal erSsf = scale2(item.ssfEmployer());
                BigDecimal lineTotal = empSsf.add(erSsf);
                if (lineTotal.signum() <= 0) {
                    continue;
                }
                EmployeeDto emp = exportRow.employee();
                Row r = sheet.createRow(rowIdx++);
                r.createCell(0).setCellValue(emp != null ? safe(emp.ssfNo()) : "");
                r.createCell(1).setCellValue(safe(item.employeeCode()));
                r.createCell(2).setCellValue(safe(item.employeeName()));
                setNumCell(r, 3, exportRow.basicSalary(), numStyle);
                setNumCell(r, 4, empSsf, numStyle);
                setNumCell(r, 5, erSsf, numStyle);
                setNumCell(r, 6, lineTotal, numStyle);
                r.createCell(7).setCellValue(dataset.run().bsYear());
                r.createCell(8).setCellValue(dataset.run().bsMonth());

                totalBasic = totalBasic.add(scale2(exportRow.basicSalary()));
                totalEmpSsf = totalEmpSsf.add(empSsf);
                totalErSsf = totalErSsf.add(erSsf);
                totalCombinedSsf = totalCombinedSsf.add(lineTotal);
            }

            Row totalRow = sheet.createRow(rowIdx);
            Cell totalLabel = totalRow.createCell(0);
            totalLabel.setCellValue("TOTAL");
            totalLabel.setCellStyle(boldNumStyle);
            setNumCell(totalRow, 3, totalBasic, boldNumStyle);
            setNumCell(totalRow, 4, totalEmpSsf, boldNumStyle);
            setNumCell(totalRow, 5, totalErSsf, boldNumStyle);
            setNumCell(totalRow, 6, totalCombinedSsf, boldNumStyle);

            for (int i = 0; i < cols.length; i++) {
                sheet.autoSizeColumn(i);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new RuntimeException("Failed to export SSF Excel sheet: " + ex.getMessage(), ex);
        }
    }

    byte[] renderBankTransferExcel(PayrollExportDataset dataset) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Bank Bulk Transfer");
            CellStyle titleStyle = createTitleStyle(wb);
            CellStyle headerStyle = createHeaderStyle(wb);
            CellStyle numStyle = createNumberStyle(wb);
            CellStyle boldNumStyle = createBoldNumberStyle(wb);

            int rowIdx = 0;
            Row titleRow = sheet.createRow(rowIdx++);
            Cell tCell = titleRow.createCell(0);
            tCell.setCellValue(dataset.companyName() + " — Bank Bulk Salary Transfer (" + dataset.periodLabelBs() + ")");
            tCell.setCellStyle(titleStyle);

            Row subRow = sheet.createRow(rowIdx++);
            subRow.createCell(0).setCellValue("Run: " + dataset.run().runNumber() + " | Branch: " + dataset.branchName() + " | Excludes ON_HOLD employees");
            rowIdx++;

            String[] cols = {
                    "Beneficiary Name", "Bank Name", "Account Number", "Net Pay Amount", "Remarks"
            };
            Row header = sheet.createRow(rowIdx++);
            for (int i = 0; i < cols.length; i++) {
                Cell c = header.createCell(i);
                c.setCellValue(cols[i]);
                c.setCellStyle(headerStyle);
            }

            BigDecimal totalNet = ZERO;
            String shortRemarks = dataset.run().runNumber() + " - " + dataset.run().bsYear() + "/" + String.format("%02d", dataset.run().bsMonth());
            for (PayrollExportRow exportRow : dataset.rows()) {
                PayrollRunItemDto item = exportRow.item();
                if (item.paymentStatus() == PayrollItemPaymentStatus.ON_HOLD) {
                    continue;
                }
                BigDecimal netPay = scale2(item.netPay());
                if (netPay.signum() <= 0) {
                    continue;
                }
                EmployeeDto emp = exportRow.employee();
                Row r = sheet.createRow(rowIdx++);
                r.createCell(0).setCellValue(safe(item.employeeName()));
                r.createCell(1).setCellValue(emp != null ? safe(emp.bankName()) : "");
                r.createCell(2).setCellValue(emp != null ? safe(emp.bankAccountNo()) : "");
                setNumCell(r, 3, netPay, numStyle);
                r.createCell(4).setCellValue(shortRemarks);
                totalNet = totalNet.add(netPay);
            }

            Row totalRow = sheet.createRow(rowIdx);
            Cell totalLabel = totalRow.createCell(0);
            totalLabel.setCellValue("TOTAL TRANSFER");
            totalLabel.setCellStyle(boldNumStyle);
            setNumCell(totalRow, 3, totalNet, boldNumStyle);

            for (int i = 0; i < cols.length; i++) {
                sheet.autoSizeColumn(i);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new RuntimeException("Failed to export Bank Bulk Transfer Excel: " + ex.getMessage(), ex);
        }
    }

    private PayrollRunDto loadScopedRun(Long runId) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        PayrollRunDto run = runPort.findRunById(tenantId, companyId, runId)
                .orElseThrow(() -> new HrResourceNotFoundException("Payroll run", runId));
        branchScopeGuard.assertEntityBranchAccess(run.branchId());
        return run;
    }

    private List<PayrollRunItemLineDto> filterLines(PayrollRunItemDto item, ComponentType type) {
        if (item.lines() == null) {
            return List.of();
        }
        return item.lines().stream()
                .filter(l -> l.componentType() == type && l.amount() != null && l.amount().signum() > 0)
                .toList();
    }

    private BigDecimal resolveBasicSalary(PayrollRunItemDto item, EmployeeDto emp) {
        if (item.lines() != null) {
            BigDecimal fromLines = item.lines().stream()
                    .filter(l -> l.componentType() == ComponentType.EARNING && "BASIC".equalsIgnoreCase(l.componentCode()))
                    .map(PayrollRunItemLineDto::amount)
                    .filter(a -> a != null)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (fromLines.signum() > 0) {
                return scale2(fromLines);
            }
        }
        return emp != null && emp.baseMonthlySalary() != null ? scale2(emp.baseMonthlySalary()) : ZERO;
    }

    private BigDecimal resolveAllowancesTotal(PayrollRunItemDto item) {
        if (item.lines() == null) {
            return ZERO;
        }
        BigDecimal sum = item.lines().stream()
                .filter(l -> l.componentType() == ComponentType.EARNING
                        && !"BASIC".equalsIgnoreCase(l.componentCode())
                        && !"OVERTIME".equalsIgnoreCase(l.componentCode()))
                .map(PayrollRunItemLineDto::amount)
                .filter(a -> a != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return scale2(sum);
    }

    private BigDecimal resolveCustomDeductionsTotal(PayrollRunItemDto item) {
        if (item.lines() == null) {
            return ZERO;
        }
        BigDecimal sum = item.lines().stream()
                .filter(l -> l.componentType() == ComponentType.DEDUCTION
                        && l.componentCode() != null
                        && !STATUTORY_DEDUCTION_CODES.contains(l.componentCode().trim().toUpperCase()))
                .map(PayrollRunItemLineDto::amount)
                .filter(a -> a != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return scale2(sum);
    }

    private LocalDate resolvePaymentDateAd(Instant itemPaidAt, PayrollRunDto run, LocalDate bsMonthEndAd) {
        if (itemPaidAt != null) {
            return itemPaidAt.atZone(KTM_ZONE).toLocalDate();
        }
        if (run.disbursedAt() != null) {
            return run.disbursedAt().atZone(KTM_ZONE).toLocalDate();
        }
        if (run.approvedAt() != null) {
            return run.approvedAt().atZone(KTM_ZONE).toLocalDate();
        }
        return bsMonthEndAd;
    }

    private LocalDate resolveBsMonthStartAd(int bsYear, int bsMonth) {
        try {
            return NepaliDateConverter.toAd(bsYear, bsMonth, 1);
        } catch (Exception ignored) {
            return LocalDate.now(KTM_ZONE);
        }
    }

    private LocalDate resolveBsMonthEndAd(int bsYear, int bsMonth) {
        try {
            int lastDay = BsCalendarData.daysInMonth(bsYear, bsMonth);
            return NepaliDateConverter.toAd(bsYear, bsMonth, lastDay);
        } catch (Exception ignored) {
            return LocalDate.now(KTM_ZONE);
        }
    }

    private String resolveBsMonthName(int bsMonth) {
        if (bsMonth >= 1 && bsMonth < BsCalendarData.MONTH_NAMES_EN.length) {
            return BsCalendarData.MONTH_NAMES_EN[bsMonth];
        }
        return "Month " + bsMonth;
    }

    private String formatBsDate(LocalDate adDate) {
        if (NepaliDateConverter.isConvertible(adDate)) {
            return NepaliDateConverter.format(adDate);
        }
        return adDate.format(AD_FMT);
    }

    private void addMetaCell(
            PdfPTable table,
            String label,
            String value,
            com.lowagie.text.Font labelFont,
            com.lowagie.text.Font valueFont
    ) {
        PdfPCell lCell = new PdfPCell(new Phrase(label, labelFont));
        lCell.setBackgroundColor(new Color(248, 250, 252));
        lCell.setPadding(5);
        lCell.setBorderColor(new Color(226, 232, 240));
        table.addCell(lCell);

        PdfPCell vCell = new PdfPCell(new Phrase(value, valueFont));
        vCell.setPadding(5);
        vCell.setBorderColor(new Color(226, 232, 240));
        table.addCell(vCell);
    }

    private void addPdfHeaderCell(PdfPTable table, String text, com.lowagie.text.Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(new Color(30, 41, 59));
        cell.setHorizontalAlignment(align);
        cell.setPadding(6);
        cell.setBorderColor(new Color(30, 41, 59));
        table.addCell(cell);
    }

    private void addPdfCell(PdfPTable table, String text, com.lowagie.text.Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setHorizontalAlignment(align);
        cell.setPadding(5);
        cell.setBorderColor(new Color(226, 232, 240));
        table.addCell(cell);
    }

    private void addPdfTotalCell(PdfPTable table, String text, com.lowagie.text.Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(new Color(241, 245, 249));
        cell.setHorizontalAlignment(align);
        cell.setPadding(6);
        cell.setBorderColor(new Color(203, 213, 225));
        table.addCell(cell);
    }

    private void addSignatureCell(PdfPTable table, String label, com.lowagie.text.Font font) throws DocumentException {
        PdfPCell cell = new PdfPCell(new Phrase("\n\n_______________________\n" + label, font));
        cell.setBorder(PdfPCell.NO_BORDER);
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        cell.setPaddingTop(10);
        table.addCell(cell);
    }

    private void appendCsvRow(StringBuilder sb, String[] fields) {
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escapeCsv(fields[i]));
        }
        sb.append('\n');
    }

    private String escapeCsv(String value) {
        String s = value != null ? value : "";
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    private CellStyle createTitleStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        Font font = wb.createFont();
        font.setBold(true);
        font.setFontHeightInPoints((short) 13);
        style.setFont(font);
        return style;
    }

    private CellStyle createHeaderStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        Font font = wb.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private CellStyle createNumberStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        DataFormat fmt = wb.createDataFormat();
        style.setDataFormat(fmt.getFormat("#,##0.00"));
        return style;
    }

    private CellStyle createBoldNumberStyle(Workbook wb) {
        CellStyle style = createNumberStyle(wb);
        Font font = wb.createFont();
        font.setBold(true);
        style.setFont(font);
        return style;
    }

    private void setNumCell(Row row, int col, BigDecimal val, CellStyle style) {
        Cell c = row.createCell(col);
        c.setCellValue(scale2(val).doubleValue());
        c.setCellStyle(style);
    }

    private String excelColLetter(int colIndexZeroBased) {
        int n = colIndexZeroBased + 1;
        StringBuilder sb = new StringBuilder();
        while (n > 0) {
            int rem = (n - 1) % 26;
            sb.insert(0, (char) ('A' + rem));
            n = (n - 1) / 26;
        }
        return sb.toString();
    }

    private BigDecimal scale2(BigDecimal v) {
        return v != null ? v.setScale(2, RoundingMode.HALF_UP) : ZERO;
    }

    private BigDecimal nonNeg(BigDecimal v) {
        return v != null && v.signum() > 0 ? scale2(v) : ZERO;
    }

    private String fmtMoney(BigDecimal v) {
        return String.format("%,.2f", scale2(v));
    }

    private String formatSsfEpf(EmployeeDto emp) {
        if (emp == null) {
            return "—";
        }
        String ssf = safe(emp.ssfNo());
        String epf = safe(emp.epfNo());
        if (!ssf.isEmpty() && !epf.isEmpty()) {
            return "SSF: " + ssf + " / EPF: " + epf;
        }
        if (!ssf.isEmpty()) {
            return "SSF: " + ssf;
        }
        if (!epf.isEmpty()) {
            return "EPF: " + epf;
        }
        return "—";
    }

    private String safe(String s) {
        return s != null ? s.trim() : "";
    }

    private String dashIfBlank(String s) {
        return s != null && !s.isBlank() ? s.trim() : "—";
    }

    private String firstNonBlank(String... candidates) {
        for (String c : candidates) {
            if (c != null && !c.isBlank()) {
                return c.trim();
            }
        }
        return "";
    }

    private String safeSlug(String s) {
        return s.replaceAll("[^A-Za-z0-9._-]+", "-");
    }
}
