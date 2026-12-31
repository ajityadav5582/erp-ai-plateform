package com.erp.business.hr.infrastructure.web;

import com.erp.business.hr.application.model.HrEnums.EmployeeStatus;
import com.erp.business.hr.application.model.HrEnums.PayrollLoanStatus;
import com.erp.business.hr.application.model.HrEnums.PayrollRunStatus;
import com.erp.business.hr.application.service.AttendanceSummaryService;
import com.erp.business.hr.application.service.HrEmployeeService;
import com.erp.business.hr.application.service.PayrollConfigService;
import com.erp.business.hr.application.service.PayrollExportService;
import com.erp.business.hr.application.service.PayrollLoanService;
import com.erp.business.hr.application.service.PayrollRunService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class HrControllersWebMvcTest {

    @Mock
    private HrEmployeeService employeeService;
    @Mock
    private AttendanceSummaryService attendanceService;
    @Mock
    private PayrollConfigService configService;
    @Mock
    private PayrollLoanService loanService;
    @Mock
    private PayrollRunService runService;
    @Mock
    private PayrollExportService exportService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(
                new HrEmployeeController(employeeService),
                new HrAttendanceController(attendanceService),
                new HrConfigController(configService),
                new HrLoanController(loanService),
                new HrPayrollRunController(runService, exportService)
        ).build();
    }

    @Test
    void queryParametersAndPathVariablesBindCleanly() throws Exception {
        when(employeeService.listEmployees(null, null, EmployeeStatus.ACTIVE, null)).thenReturn(List.of());
        when(attendanceService.listSummaries(2083, 9, null)).thenReturn(List.of());
        when(loanService.listLoans(null, null, PayrollLoanStatus.APPROVED)).thenReturn(List.of());
        when(runService.listRuns(null, 2083, 9, PayrollRunStatus.DRAFT)).thenReturn(List.of());
        when(exportService.resolveRunFilePrefix(77L)).thenReturn("PR-B5-2083-09-001");
        when(exportService.exportEtdsCsv(77L)).thenReturn("H1\n".getBytes());

        mockMvc.perform(get("/api/v1/hr/employees").param("status", "ACTIVE"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/hr/attendance-summaries").param("bsYear", "2083").param("bsMonth", "9"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/hr/config"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/hr/loans").param("status", "APPROVED"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/hr/payroll-runs")
                        .param("bsYear", "2083")
                        .param("bsMonth", "9")
                        .param("status", "DRAFT"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/hr/payroll-runs/77/exports/etds.csv"))
                .andExpect(status().isOk());

        verify(employeeService).listEmployees(null, null, EmployeeStatus.ACTIVE, null);
        verify(attendanceService).listSummaries(2083, 9, null);
        verify(configService).getConfig(null);
        verify(loanService).listLoans(null, null, PayrollLoanStatus.APPROVED);
        verify(runService).listRuns(null, 2083, 9, PayrollRunStatus.DRAFT);
    }
}

