package com.erp.business.finance.interfaces.rest.loan;

import com.erp.business.finance.application.loan.LoanService;
import com.erp.business.finance.application.loan.dto.LoanDetailResponse;
import com.erp.business.finance.application.loan.dto.LoanResponse;
import com.erp.business.finance.application.loan.dto.LoansReportRowResponse;
import com.erp.business.finance.application.loan.dto.LoansSummaryReportResponse;
import com.erp.business.finance.application.loan.dto.UpdateLoanRequest;
import com.erp.business.finance.application.loan.dto.YearEndInterestPreviewResponse;
import com.erp.business.finance.domain.loan.DisbursementMode;
import com.erp.business.finance.domain.loan.LenderType;
import com.erp.business.finance.domain.loan.LoanStatus;
import com.erp.business.finance.domain.loan.LoanType;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.shared.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class LoanControllerRouteTest {

    @Mock
    private LoanService loanService;
    @Mock
    private BusinessContextAccessor contextAccessor;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        when(contextAccessor.getTenantId()).thenReturn(1L);
        when(contextAccessor.getCompanyId()).thenReturn(2L);
        mockMvc = MockMvcBuilders.standaloneSetup(new LoanController(loanService, contextAccessor))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void yearEndInterestRouteDoesNotCollideWithNumericIdRoute() throws Exception {
        YearEndInterestPreviewResponse preview = new YearEndInterestPreviewResponse(
                82L,
                "2082/83",
                LocalDate.of(2026, 7, 16),
                LocalDate.of(2026, 7, 17),
                new BigDecimal("12500.00"),
                1,
                0,
                List.of()
        );
        when(loanService.getYearEndInterestPreview(1L, 2L, null, 82L)).thenReturn(preview);

        mockMvc.perform(get("/api/v1/finance/loans/year-end-interest").param("fiscalYearId", "82"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fiscalYearId").value(82))
                .andExpect(jsonPath("$.pendingCount").value(1));

        verify(loanService).getYearEndInterestPreview(1L, 2L, null, 82L);
    }

    @Test
    void reportRouteDoesNotCollideWithNumericIdRouteAndReturnsActiveRows() throws Exception {
        LoansReportRowResponse activeRow = new LoansReportRowResponse(
                10L,
                "LN-2083-84-000001",
                LenderType.BANK,
                "Nabil Bank",
                LoanType.TERM_EMI,
                LoanStatus.ACTIVE,
                new BigDecimal("11.5000"),
                new BigDecimal("1000000.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("1000000.00"),
                new BigDecimal("200000.00"),
                new BigDecimal("800000.00")
        );
        LoansSummaryReportResponse report = new LoansSummaryReportResponse(
                82L,
                "2082/83",
                LocalDate.of(2025, 7, 17),
                LocalDate.of(2026, 7, 16),
                new BigDecimal("1000000.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("1000000.00"),
                new BigDecimal("200000.00"),
                new BigDecimal("800000.00"),
                List.of(activeRow)
        );
        when(loanService.getLoansSummaryReport(1L, 2L, null, 82L)).thenReturn(report);

        mockMvc.perform(get("/api/v1/finance/loans/report").param("fiscalYearId", "82"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fiscalYearId").value(82))
                .andExpect(jsonPath("$.rows[0].loanNumber").value("LN-2083-84-000001"))
                .andExpect(jsonPath("$.rows[0].status").value("ACTIVE"));

        verify(loanService).getLoansSummaryReport(1L, 2L, null, 82L);
    }

    @Test
    void numericIdRouteRoutesToGetLoanDetail() throws Exception {
        LoanResponse loan = new LoanResponse(
                1L,
                1L,
                2L,
                3L,
                82L,
                "LN-2083-84-000001",
                LenderType.BANK,
                "Nabil Bank",
                null,
                LoanType.TERM_EMI,
                DisbursementMode.BANK_CASH,
                100L,
                null,
                new BigDecimal("1000000.00"),
                new BigDecimal("1000000.00"),
                null,
                BigDecimal.ZERO,
                new BigDecimal("9.5000"),
                new BigDecimal("2.0000"),
                new BigDecimal("11.5000"),
                60,
                0,
                0,
                60,
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 2, 1),
                LocalDate.of(2026, 2, 1),
                new BigDecimal("21992.61"),
                false,
                BigDecimal.ZERO,
                "NPR",
                LoanStatus.ACTIVE,
                false,
                null,
                Instant.now(),
                Instant.now()
        );
        LoanDetailResponse detail = new LoanDetailResponse(loan, List.of(), List.of(), List.of());
        when(loanService.getLoanDetail(1L, 2L, 1L)).thenReturn(detail);

        mockMvc.perform(get("/api/v1/finance/loans/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loan.id").value(1))
                .andExpect(jsonPath("$.loan.loanNumber").value("LN-2083-84-000001"));

        verify(loanService).getLoanDetail(1L, 2L, 1L);
    }

    @Test
    void putLoanByNumericIdRoutesToUpdateLoan() throws Exception {
        when(contextAccessor.getUserId()).thenReturn("admin");
        LoanResponse updated = new LoanResponse(
                1L,
                1L,
                2L,
                3L,
                82L,
                "LN-2083-84-000001",
                LenderType.BANK,
                "Nabil Bank Corporate",
                "601234567",
                LoanType.TERM_EMI,
                DisbursementMode.BANK_CASH,
                100L,
                null,
                new BigDecimal("1000000.00"),
                new BigDecimal("1000000.00"),
                null,
                BigDecimal.ZERO,
                new BigDecimal("9.5000"),
                new BigDecimal("2.0000"),
                new BigDecimal("11.5000"),
                36,
                0,
                0,
                36,
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 2, 1),
                LocalDate.of(2026, 2, 1),
                new BigDecimal("32976.00"),
                false,
                BigDecimal.ZERO,
                "NPR",
                LoanStatus.ACTIVE,
                false,
                "Updated metadata",
                Instant.now(),
                Instant.now()
        );
        when(loanService.updateLoan(eq(1L), eq(2L), eq(1L), any(UpdateLoanRequest.class), eq("admin")))
                .thenReturn(updated);

        mockMvc.perform(put("/api/v1/finance/loans/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "lenderName": "Nabil Bank Corporate",
                                  "lenderPan": "601234567",
                                  "notes": "Updated metadata",
                                  "tenureMonths": 36
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.lenderName").value("Nabil Bank Corporate"))
                .andExpect(jsonPath("$.tenureMonths").value(36));

        verify(loanService).updateLoan(eq(1L), eq(2L), eq(1L), any(UpdateLoanRequest.class), eq("admin"));
    }
}
