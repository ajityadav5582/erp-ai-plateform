package com.erp.business.hr.application.service;

import com.erp.business.hr.application.model.EmployeeModels.EmployeeDto;
import com.erp.business.hr.application.model.HrEnums.EmployeeStatus;
import com.erp.business.hr.application.model.HrEnums.EmploymentType;
import com.erp.business.hr.application.model.HrEnums.Gender;
import com.erp.business.hr.application.model.HrEnums.MaritalStatus;
import com.erp.business.hr.application.model.HrEnums.PayrollItemPaymentStatus;
import com.erp.business.hr.application.model.HrEnums.PayrollRunStatus;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunDto;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunItemDto;
import com.erp.business.hr.application.model.PayrollRunModels.PayrollRunItemLineDto;
import com.erp.business.hr.application.port.out.HrEmployeePort;
import com.erp.business.hr.application.port.out.PayrollRunPort;
import com.erp.business.hr.domain.payroll.ComponentType;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.hr.domain.tax.RemoteAreaCategory;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayrollExportServiceTest {

    @Mock
    private PayrollRunPort runPort;
    @Mock
    private HrEmployeePort employeePort;
    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private BranchRepository branchRepository;
    @Mock
    private BusinessContextAccessor context;
    @Mock
    private BranchScopeGuard branchScopeGuard;

    private PayrollExportService exportService;

    private final Long tenantId = 1L;
    private final Long companyId = 10L;
    private final Long branchId = 5L;
    private final Long runId = 77L;

    @BeforeEach
    void setUp() {
        exportService = new PayrollExportService(
                runPort, employeePort, companyRepository, branchRepository, context, branchScopeGuard);

        when(context.getTenantId()).thenReturn(tenantId);
        when(context.getCompanyId()).thenReturn(companyId);

        PayrollRunDto run = new PayrollRunDto(
                runId, branchId, 3L, 2083, 9, "PR-B5-2083-09-001", PayrollRunStatus.APPROVED,
                new BigDecimal("140000.0000"), new BigDecimal("25500.0000"), new BigDecimal("16000.0000"),
                new BigDecimal("3500.0000"), new BigDecimal("114500.0000"),
                "PAYROLL-ACCRUAL-PR-B5-2083-09-001", null,
                "admin", Instant.parse("2026-12-30T10:00:00Z"), "2083-09-15",
                null, null, null
        );
        when(runPort.findRunById(tenantId, companyId, runId)).thenReturn(Optional.of(run));

        EmployeeDto emp1 = new EmployeeDto(
                11L, branchId, null, "EMP-001", "Sita Rai", "600111222", "SSF-1001", null, null,
                MaritalStatus.SINGLE, Gender.FEMALE, false, RemoteAreaCategory.NONE, EmploymentType.FULL_TIME,
                "Finance", "Accountant", "Nabil Bank", "010100123456",
                LocalDate.of(2025, 1, 1), "2081-09-17", null, null,
                EmployeeStatus.ACTIVE, null, new BigDecimal("80000.0000")
        );
        EmployeeDto emp2 = new EmployeeDto(
                12L, branchId, null, "EMP-002", "Ram Thapa", "600333444", null, null, null,
                MaritalStatus.MARRIED, Gender.MALE, false, RemoteAreaCategory.NONE, EmploymentType.FULL_TIME,
                "Operations", "Manager", "Global IME Bank", "020200654321",
                LocalDate.of(2025, 1, 1), "2081-09-17", null, null,
                EmployeeStatus.ACTIVE, null, new BigDecimal("60000.0000")
        );
        when(employeePort.searchEmployees(tenantId, companyId, null, null, null, null))
                .thenReturn(List.of(emp1, emp2));

        PayrollRunItemDto item1 = new PayrollRunItemDto(
                901L, branchId, runId, 11L, "EMP-001", "Sita Rai",
                new BigDecimal("80000.0000"), new BigDecimal("8800.0000"), new BigDecimal("16000.0000"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("700000.0000"), new BigDecimal("2200.0000"), new BigDecimal("700.0000"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("68300.0000"), PayrollItemPaymentStatus.PENDING, null, null,
                List.of(
                        new PayrollRunItemLineDto(1L, "BASIC", "Basic Salary", ComponentType.EARNING, new BigDecimal("80000.0000")),
                        new PayrollRunItemLineDto(2L, "SSF_EMP", "SSF (Employee)", ComponentType.DEDUCTION, new BigDecimal("8800.0000")),
                        new PayrollRunItemLineDto(3L, "SST", "Social Security Tax (1%)", ComponentType.DEDUCTION, new BigDecimal("700.0000")),
                        new PayrollRunItemLineDto(4L, "TDS", "Salary TDS", ComponentType.DEDUCTION, new BigDecimal("2200.0000"))
                )
        );
        PayrollRunItemDto item2 = new PayrollRunItemDto(
                902L, branchId, runId, 12L, "EMP-002", "Ram Thapa",
                new BigDecimal("60000.0000"), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("720000.0000"), BigDecimal.ZERO, new BigDecimal("600.0000"),
                new BigDecimal("5000.0000"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("54400.0000"), PayrollItemPaymentStatus.ON_HOLD, null, null,
                List.of(
                        new PayrollRunItemLineDto(5L, "BASIC", "Basic Salary", ComponentType.EARNING, new BigDecimal("60000.0000")),
                        new PayrollRunItemLineDto(6L, "LOAN_EMI", "Advance / Loan EMI", ComponentType.DEDUCTION, new BigDecimal("5000.0000")),
                        new PayrollRunItemLineDto(7L, "SST", "Social Security Tax (1%)", ComponentType.DEDUCTION, new BigDecimal("600.0000"))
                )
        );
        when(runPort.listRunItems(tenantId, companyId, runId)).thenReturn(List.of(item1, item2));

        Company company = Company.create(tenantId, "KODBIZ", "Kodbiz Pvt Ltd")
                .toBuilder().panNumber("609998887").address("Kathmandu").build();
        when(companyRepository.findByTenantIdAndId(tenantId, companyId)).thenReturn(Optional.of(company));

        Branch branch = Branch.builder().branchCode("HO").branchName("Head Office").build();
        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, branchId))
                .thenReturn(Optional.of(branch));
    }

    @Test
    void exportsPdfAndSpreadsheets_respectFiltersAndTotals() throws Exception {
        byte[] singlePdf = exportService.exportSinglePayslipPdf(runId, 901L);
        assertTrue(new String(singlePdf, 0, 4, StandardCharsets.US_ASCII).equals("%PDF"));

        byte[] allPdf = exportService.exportAllPayslipsPdf(runId);
        assertTrue(allPdf.length > singlePdf.length);

        byte[] salarySheetBytes = exportService.exportSalarySheetExcel(runId);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(salarySheetBytes))) {
            Sheet sheet = wb.getSheet("Salary Sheet");
            Row header = sheet.getRow(3);
            assertEquals("Emp Code", header.getCell(0).getStringCellValue());
            Row row1 = sheet.getRow(4);
            assertEquals("EMP-001", row1.getCell(0).getStringCellValue());
            assertEquals(80000.0, row1.getCell(4).getNumericCellValue(), 0.01);
            Row totalRow = sheet.getRow(6);
            assertEquals("TOTAL", totalRow.getCell(0).getStringCellValue());
            assertEquals("SUM(S5:S6)", totalRow.getCell(18).getCellFormula());
        }

        byte[] bankBytes = exportService.exportBankTransferExcel(runId);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bankBytes))) {
            Sheet sheet = wb.getSheet("Bank Bulk Transfer");
            // Only Sita Rai (PENDING); Ram Thapa (ON_HOLD) must be excluded -> rows 4 is data, row 5 is TOTAL
            assertEquals("Sita Rai", sheet.getRow(4).getCell(0).getStringCellValue());
            assertEquals("010100123456", sheet.getRow(4).getCell(2).getStringCellValue());
            assertEquals(68300.0, sheet.getRow(4).getCell(3).getNumericCellValue(), 0.01);
            assertEquals("TOTAL TRANSFER", sheet.getRow(5).getCell(0).getStringCellValue());
            assertEquals(68300.0, sheet.getRow(5).getCell(3).getNumericCellValue(), 0.01);
        }

        byte[] ssfBytes = exportService.exportSsfExcel(runId);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(ssfBytes))) {
            Sheet sheet = wb.getSheet("SSF Upload");
            // Only Sita Rai has SSF; Ram Thapa (zero SSF) must be excluded -> row 4 is data, row 5 is TOTAL
            assertEquals("SSF-1001", sheet.getRow(4).getCell(0).getStringCellValue());
            assertEquals(8800.0, sheet.getRow(4).getCell(4).getNumericCellValue(), 0.01);
            assertEquals(16000.0, sheet.getRow(4).getCell(5).getNumericCellValue(), 0.01);
            assertEquals(24800.0, sheet.getRow(4).getCell(6).getNumericCellValue(), 0.01);
            assertEquals("TOTAL", sheet.getRow(5).getCell(0).getStringCellValue());
        }

        String csv = new String(exportService.exportEtdsCsv(runId), StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFF"));
        assertTrue(csv.contains("SEC_87_SST"));
        assertTrue(csv.contains("SEC_87_SALARY"));
        assertTrue(csv.contains("600111222"));
        assertTrue(csv.contains("600333444"));
        assertFalse(csv.contains("Nabil Bank")); // Bank details stay out of e-TDS CSV
    }
}
