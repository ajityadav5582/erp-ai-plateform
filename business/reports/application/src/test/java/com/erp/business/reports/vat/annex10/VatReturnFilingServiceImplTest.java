package com.erp.business.reports.vat.annex10;

import com.erp.business.reports.export.VatReportExportService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.common.nepali.date.BsCalendarData;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.FiscalYearScopeGuard;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.security.web.SecurityExceptionHandler;
import com.erp.platform.shared.web.GlobalExceptionHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class VatReturnFilingServiceImplTest {

    @Mock
    private VatReturnRepository vatReturnRepository;

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private CompanyFiscalYearRepository companyFiscalYearRepository;

    @Mock
    private BusinessContextAccessor context;

    @Mock
    private VatReturnService vatReturnService;

    @Mock
    private VatReportExportService exportService;

    @Mock
    private FiscalYearScopeGuard fiscalYearScopeGuard;

    @Mock
    private BranchScopeGuard branchScopeGuard;

    private VatReturnFilingServiceImpl service;
    private ObjectMapper objectMapper;

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;
    private static final Long FISCAL_YEAR_ID = 100L;

    @BeforeEach
    void setUp() {
        service = new VatReturnFilingServiceImpl(
                vatReturnRepository,
                companyRepository,
                companyFiscalYearRepository,
                context
        );
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    }

    @Test
    @DisplayName("Filing a VAT return locks Company first, saves return, and advances books_lock_date and books_closed_up_to")
    void recordFiledReturnAdvancesBooksLockDateForwardAndLocksCompanyFirst() {
        int bsYear = 2083;
        int bsMonth = 4; // Shrawan
        LocalDate expectedStart = NepaliDate.of(bsYear, bsMonth, 1).toAdDate();
        LocalDate expectedEnd = NepaliDate.of(bsYear, bsMonth, BsCalendarData.daysInMonth(bsYear, bsMonth)).toAdDate();

        Company company = Company.create(TENANT_ID, "CMP-10", "Himalayan Traders");
        ReflectionTestUtils.setField(company, "id", COMPANY_ID);

        when(context.isAnyAdmin()).thenReturn(true);
        when(context.getUserId()).thenReturn("42");
        when(companyRepository.findByIdForUpdate(COMPANY_ID)).thenReturn(Optional.of(company));
        when(vatReturnRepository.existsByTenantIdAndCompanyIdAndBsYearAndBsMonth(TENANT_ID, COMPANY_ID, bsYear, bsMonth))
                .thenReturn(false);
        when(vatReturnRepository.saveAndFlush(any(VatReturn.class))).thenAnswer(inv -> {
            VatReturn saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 501L);
            return saved;
        });
        when(companyRepository.save(any(Company.class))).thenAnswer(inv -> inv.getArgument(0));

        RecordVatReturnRequest request = new RecordVatReturnRequest(
                FISCAL_YEAR_ID,
                bsYear,
                bsMonth,
                "IRD-2083-04-0001",
                expectedEnd.plusDays(10),
                new BigDecimal("13000.00"),
                new BigDecimal("5000.00"),
                new BigDecimal("8000.00"),
                "Shrawan VAT return filed on IRD portal"
        );

        VatReturnFilingResponse response = service.recordFiledReturn(TENANT_ID, COMPANY_ID, request);

        assertThat(response.id()).isEqualTo(501L);
        assertThat(response.bsYear()).isEqualTo(bsYear);
        assertThat(response.bsMonth()).isEqualTo(bsMonth);
        assertThat(response.periodStartDate()).isEqualTo(expectedStart);
        assertThat(response.periodEndDate()).isEqualTo(expectedEnd);
        assertThat(response.filedBy()).isEqualTo(42L);
        assertThat(response.companyBooksLockDate()).isEqualTo(expectedEnd);

        // Both lock columns kept strictly in sync
        assertThat(company.getBooksLockDate()).isEqualTo(expectedEnd);
        assertThat(company.getBooksClosedUpTo()).isEqualTo(expectedEnd);

        // Consistent lock ordering: Company FOR UPDATE before inserting vat_returns
        InOrder ordered = inOrder(companyRepository, vatReturnRepository);
        ordered.verify(companyRepository).findByIdForUpdate(COMPANY_ID);
        ordered.verify(vatReturnRepository).saveAndFlush(any(VatReturn.class));
        ordered.verify(companyRepository).save(company);
    }

    @Test
    @DisplayName("Filing an earlier BS month never moves books_lock_date backward when already later")
    void recordFiledReturnNeverMovesBooksLockDateBackward() {
        int earlierBsYear = 2083;
        int earlierBsMonth = 4; // Shrawan
        int laterBsMonth = 6; // Ashwin
        LocalDate earlierMonthEnd = NepaliDate.of(earlierBsYear, earlierBsMonth,
                BsCalendarData.daysInMonth(earlierBsYear, earlierBsMonth)).toAdDate();
        LocalDate existingLaterLockDate = NepaliDate.of(earlierBsYear, laterBsMonth,
                BsCalendarData.daysInMonth(earlierBsYear, laterBsMonth)).toAdDate();

        Company company = Company.create(TENANT_ID, "CMP-10", "Himalayan Traders");
        ReflectionTestUtils.setField(company, "id", COMPANY_ID);
        company.updateBooksLockDate(existingLaterLockDate);

        when(context.isAnyAdmin()).thenReturn(true);
        when(context.getUserId()).thenReturn("42");
        when(companyRepository.findByIdForUpdate(COMPANY_ID)).thenReturn(Optional.of(company));
        when(vatReturnRepository.existsByTenantIdAndCompanyIdAndBsYearAndBsMonth(
                TENANT_ID, COMPANY_ID, earlierBsYear, earlierBsMonth))
                .thenReturn(false);
        when(vatReturnRepository.saveAndFlush(any(VatReturn.class))).thenAnswer(inv -> {
            VatReturn saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 502L);
            return saved;
        });

        RecordVatReturnRequest request = new RecordVatReturnRequest(
                FISCAL_YEAR_ID,
                earlierBsYear,
                earlierBsMonth,
                "IRD-2083-04-BACKFILL",
                earlierMonthEnd.plusDays(15),
                new BigDecimal("1000.00"),
                new BigDecimal("200.00"),
                new BigDecimal("800.00"),
                "Backfilling prior period filing record"
        );

        VatReturnFilingResponse response = service.recordFiledReturn(TENANT_ID, COMPANY_ID, request);

        assertThat(response.periodEndDate()).isEqualTo(earlierMonthEnd);
        assertThat(response.companyBooksLockDate()).isEqualTo(existingLaterLockDate);
        assertThat(company.getBooksLockDate()).isEqualTo(existingLaterLockDate);
        assertThat(company.getBooksClosedUpTo()).isEqualTo(existingLaterLockDate);
        verify(companyRepository, never()).save(any(Company.class));
    }

    @Test
    @DisplayName("Duplicate (tenantId, companyId, bsYear, bsMonth) filing throws ConflictException mapped to HTTP 409")
    void duplicateFilingReturns409Conflict() throws Exception {
        int bsYear = 2083;
        int bsMonth = 5;

        Company company = Company.create(TENANT_ID, "CMP-10", "Himalayan Traders");
        ReflectionTestUtils.setField(company, "id", COMPANY_ID);

        when(context.isAnyAdmin()).thenReturn(true);
        when(context.getTenantId()).thenReturn(TENANT_ID);
        when(context.getCompanyId()).thenReturn(COMPANY_ID);
        when(companyRepository.findByIdForUpdate(COMPANY_ID)).thenReturn(Optional.of(company));
        when(vatReturnRepository.existsByTenantIdAndCompanyIdAndBsYearAndBsMonth(TENANT_ID, COMPANY_ID, bsYear, bsMonth))
                .thenReturn(true);

        RecordVatReturnRequest request = new RecordVatReturnRequest(
                FISCAL_YEAR_ID,
                bsYear,
                bsMonth,
                "IRD-2083-05-0001",
                LocalDate.of(2026, 9, 20),
                new BigDecimal("5000.00"),
                new BigDecimal("1000.00"),
                new BigDecimal("4000.00"),
                null
        );

        assertThatThrownBy(() -> service.recordFiledReturn(TENANT_ID, COMPANY_ID, request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already been recorded");

        verify(vatReturnRepository, never()).saveAndFlush(any(VatReturn.class));
        verify(companyRepository, never()).save(any(Company.class));

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new VatReturnController(
                        vatReturnService, exportService, context, fiscalYearScopeGuard, branchScopeGuard,
                        companyRepository, companyFiscalYearRepository, objectMapper, service))
                .setControllerAdvice(new SecurityExceptionHandler(), new GlobalExceptionHandler())
                .build();

        mockMvc.perform(post("/api/v1/reports/vat/annex-10/returns")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    @DisplayName("Database unique-constraint race on duplicate filing is converted to ConflictException")
    void databaseUniqueViolationConvertsToConflictException() {
        int bsYear = 2083;
        int bsMonth = 5;

        Company company = Company.create(TENANT_ID, "CMP-10", "Himalayan Traders");
        ReflectionTestUtils.setField(company, "id", COMPANY_ID);

        when(context.isAnyAdmin()).thenReturn(true);
        when(context.getUserId()).thenReturn("42");
        when(companyRepository.findByIdForUpdate(COMPANY_ID)).thenReturn(Optional.of(company));
        when(vatReturnRepository.existsByTenantIdAndCompanyIdAndBsYearAndBsMonth(TENANT_ID, COMPANY_ID, bsYear, bsMonth))
                .thenReturn(false);
        when(vatReturnRepository.saveAndFlush(any(VatReturn.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key uq_vat_returns_company_bs_period"));

        RecordVatReturnRequest request = new RecordVatReturnRequest(
                FISCAL_YEAR_ID,
                bsYear,
                bsMonth,
                "IRD-2083-05-0001",
                LocalDate.of(2026, 9, 20),
                BigDecimal.TEN,
                BigDecimal.ZERO,
                BigDecimal.TEN,
                null
        );

        assertThatThrownBy(() -> service.recordFiledReturn(TENANT_ID, COMPANY_ID, request))
                .isInstanceOf(ConflictException.class);
        verify(companyRepository, never()).save(any(Company.class));
    }

    @Test
    @DisplayName("Non-admin user attempting to record filed VAT return is rejected with HTTP 403 AccessDeniedException")
    void nonAdminUserRejectedWith403() throws Exception {
        when(context.isAnyAdmin()).thenReturn(false);
        when(context.getTenantId()).thenReturn(TENANT_ID);
        when(context.getCompanyId()).thenReturn(COMPANY_ID);

        RecordVatReturnRequest request = new RecordVatReturnRequest(
                FISCAL_YEAR_ID,
                2083,
                4,
                "IRD-2083-04-0001",
                LocalDate.of(2026, 8, 25),
                BigDecimal.TEN,
                BigDecimal.ZERO,
                BigDecimal.TEN,
                null
        );

        assertThatThrownBy(() -> service.recordFiledReturn(TENANT_ID, COMPANY_ID, request))
                .isInstanceOf(AccessDeniedException.class);

        verify(companyRepository, never()).findByIdForUpdate(any());
        verify(vatReturnRepository, never()).saveAndFlush(any());

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new VatReturnController(
                        vatReturnService, exportService, context, fiscalYearScopeGuard, branchScopeGuard,
                        companyRepository, companyFiscalYearRepository, objectMapper, service))
                .setControllerAdvice(new SecurityExceptionHandler(), new GlobalExceptionHandler())
                .build();

        mockMvc.perform(post("/api/v1/reports/vat/annex-10/returns")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Filing a VAT return that advances booksLockDate is rejected with ConflictException when blocking POS jobs exist")
    void recordFiledReturnBlockedByPendingPosJobs() {
        var preCheckPort = org.mockito.Mockito.mock(com.erp.platform.shared.pos.PosLockDatePreCheckPort.class);
        service.setPosLockDatePreCheckPort(preCheckPort);

        int bsYear = 2083;
        int bsMonth = 4;
        LocalDate expectedEnd = NepaliDate.of(bsYear, bsMonth, BsCalendarData.daysInMonth(bsYear, bsMonth)).toAdDate();

        Company company = Company.create(TENANT_ID, "CMP-10", "Himalayan Traders");
        ReflectionTestUtils.setField(company, "id", COMPANY_ID);

        when(context.isAnyAdmin()).thenReturn(true);
        when(companyRepository.findByIdForUpdate(COMPANY_ID)).thenReturn(Optional.of(company));
        when(vatReturnRepository.existsByTenantIdAndCompanyIdAndBsYearAndBsMonth(TENANT_ID, COMPANY_ID, bsYear, bsMonth))
                .thenReturn(false);
        when(preCheckPort.countBlockingJobsUpToDate(TENANT_ID, COMPANY_ID, expectedEnd)).thenReturn(2L);

        RecordVatReturnRequest request = new RecordVatReturnRequest(
                FISCAL_YEAR_ID,
                bsYear,
                bsMonth,
                "IRD-2083-04-0002",
                expectedEnd.plusDays(5),
                new BigDecimal("13000.00"),
                new BigDecimal("5000.00"),
                new BigDecimal("8000.00"),
                null
        );

        assertThatThrownBy(() -> service.recordFiledReturn(TENANT_ID, COMPANY_ID, request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("2 POS integration job(s) are still PENDING or FAILED");

        verify(vatReturnRepository, never()).saveAndFlush(any());
        verify(companyRepository, never()).save(any());
    }

    @Test
    @DisplayName("Filing a VAT return that advances booksLockDate succeeds when zero blocking POS jobs exist")
    void recordFiledReturnSucceedsWhenPosJobsClear() {
        var preCheckPort = org.mockito.Mockito.mock(com.erp.platform.shared.pos.PosLockDatePreCheckPort.class);
        service.setPosLockDatePreCheckPort(preCheckPort);

        int bsYear = 2083;
        int bsMonth = 4;
        LocalDate expectedEnd = NepaliDate.of(bsYear, bsMonth, BsCalendarData.daysInMonth(bsYear, bsMonth)).toAdDate();

        Company company = Company.create(TENANT_ID, "CMP-10", "Himalayan Traders");
        ReflectionTestUtils.setField(company, "id", COMPANY_ID);

        when(context.isAnyAdmin()).thenReturn(true);
        when(context.getUserId()).thenReturn("42");
        when(companyRepository.findByIdForUpdate(COMPANY_ID)).thenReturn(Optional.of(company));
        when(vatReturnRepository.existsByTenantIdAndCompanyIdAndBsYearAndBsMonth(TENANT_ID, COMPANY_ID, bsYear, bsMonth))
                .thenReturn(false);
        when(preCheckPort.countBlockingJobsUpToDate(TENANT_ID, COMPANY_ID, expectedEnd)).thenReturn(0L);
        when(vatReturnRepository.saveAndFlush(any(VatReturn.class))).thenAnswer(inv -> {
            VatReturn saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 502L);
            return saved;
        });
        when(companyRepository.save(any(Company.class))).thenAnswer(inv -> inv.getArgument(0));

        RecordVatReturnRequest request = new RecordVatReturnRequest(
                FISCAL_YEAR_ID,
                bsYear,
                bsMonth,
                "IRD-2083-04-0003",
                expectedEnd.plusDays(5),
                new BigDecimal("13000.00"),
                new BigDecimal("5000.00"),
                new BigDecimal("8000.00"),
                null
        );

        VatReturnFilingResponse response = service.recordFiledReturn(TENANT_ID, COMPANY_ID, request);
        assertThat(response.companyBooksLockDate()).isEqualTo(expectedEnd);
    }
}
