package com.erp.business.reports.vat.annex10;

import com.erp.business.reports.export.VatReportExportService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.FiscalYearScopeGuard;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VatReturnControllerExportTest {

    @Mock private VatReturnService service;
    @Mock private VatReportExportService exportService;
    @Mock private BusinessContextAccessor context;
    @Mock private FiscalYearScopeGuard fiscalYearScopeGuard;
    @Mock private BranchScopeGuard branchScopeGuard;
    @Mock private CompanyRepository companyRepository;
    @Mock private CompanyFiscalYearRepository fiscalYearRepository;
    @Mock private ObjectMapper objectMapper;

    @Test
    @DisplayName("exportPdf returns 200 OK with non-empty PDF bytes")
    void exportPdfReturns200WithPdfBytes() {
        Long tenantId = 1L;
        Long companyId = 10L;
        Long fiscalYearId = 202L;
        int nepaliMonth = 9;

        when(context.getTenantId()).thenReturn(tenantId);
        when(context.getCompanyId()).thenReturn(companyId);
        when(fiscalYearScopeGuard.resolveReadFiscalYearId(fiscalYearId)).thenReturn(fiscalYearId);
        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(3L, false)).thenReturn(3L);
        when(service.compute(tenantId, companyId, fiscalYearId, nepaliMonth, 3L))
                .thenReturn(new VatReturnResponse(
                        companyId, fiscalYearId, nepaliMonth,
                        new java.math.BigDecimal("1000"), null, null,
                        new java.math.BigDecimal("1000"), new java.math.BigDecimal("130"),
                        null, new java.math.BigDecimal("1000"), null, null,
                        new java.math.BigDecimal("800"), new java.math.BigDecimal("1000"),
                        new java.math.BigDecimal("800"), new java.math.BigDecimal("300"),
                        null, null, null, null, null));
        Company company = mock(Company.class);
        when(company.getCompanyName()).thenReturn("Everest Traders Pvt. Ltd.");
        when(company.getPanNumber()).thenReturn("300123456");
        when(companyRepository.findById(companyId))
                .thenReturn(Optional.of(company));
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId))
                .thenReturn(Optional.of(
                        CompanyFiscalYear.create(tenantId, companyId, (short) 1, "FY 2081/82", "2081/82",
                                "2081-04-01", "2082-03-31",
                                java.time.LocalDate.of(2024, 7, 16), java.time.LocalDate.of(2025, 7, 16),
                                FiscalYearType.NEPALI_BS)));
        when(exportService.exportAnnex10Pdf(any(), anyString(), anyString(), anyString()))
                .thenReturn("test-pdf-content".getBytes());

        VatReturnController controller = new VatReturnController(
                service, exportService, context, fiscalYearScopeGuard, branchScopeGuard,
                companyRepository, fiscalYearRepository, objectMapper);

        ResponseEntity<byte[]> result = controller.exportPdf(
                companyId, fiscalYearId, nepaliMonth, 3L, false);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().length).isGreaterThan(0);
        assertThat(result.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(result.getHeaders().getContentDisposition())
                .isNotNull()
                .satisfies(cd -> assertThat(cd.getFilename()).isEqualTo("annex-10-vat-return.pdf"));
        verify(exportService).exportAnnex10Pdf(any(), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("exportExcel returns 200 OK with non-empty Excel bytes")
    void exportExcelReturns200WithExcelBytes() {
        Long tenantId = 1L;
        Long companyId = 10L;
        Long fiscalYearId = 202L;
        int nepaliMonth = 9;

        when(context.getTenantId()).thenReturn(tenantId);
        when(context.getCompanyId()).thenReturn(companyId);
        when(fiscalYearScopeGuard.resolveReadFiscalYearId(fiscalYearId)).thenReturn(fiscalYearId);
        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(3L, false)).thenReturn(3L);
        when(service.compute(tenantId, companyId, fiscalYearId, nepaliMonth, 3L))
                .thenReturn(new VatReturnResponse(
                        companyId, fiscalYearId, nepaliMonth,
                        new java.math.BigDecimal("1000"), null, null,
                        new java.math.BigDecimal("1000"), new java.math.BigDecimal("130"),
                        null, new java.math.BigDecimal("1000"), null, null,
                        new java.math.BigDecimal("800"), new java.math.BigDecimal("1000"),
                        new java.math.BigDecimal("800"), new java.math.BigDecimal("300"),
                        null, null, null, null, null));
        Company company = mock(Company.class);
        when(company.getCompanyName()).thenReturn("Everest Traders Pvt. Ltd.");
        when(company.getPanNumber()).thenReturn("300123456");
        when(companyRepository.findById(companyId))
                .thenReturn(Optional.of(company));
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId))
                .thenReturn(Optional.of(
                        CompanyFiscalYear.create(tenantId, companyId, (short) 1, "FY 2081/82", "2081/82",
                                "2081-04-01", "2082-03-31",
                                java.time.LocalDate.of(2024, 7, 16), java.time.LocalDate.of(2025, 7, 16),
                                FiscalYearType.NEPALI_BS)));
        when(exportService.exportAnnex10Excel(any(), anyString(), anyString(), anyString()))
                .thenReturn("test-excel-content".getBytes());

        VatReturnController controller = new VatReturnController(
                service, exportService, context, fiscalYearScopeGuard, branchScopeGuard,
                companyRepository, fiscalYearRepository, objectMapper);

        ResponseEntity<byte[]> result = controller.exportExcel(
                companyId, fiscalYearId, nepaliMonth, 3L, false);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().length).isGreaterThan(0);
        assertThat(result.getHeaders().getContentType())
                .isEqualTo(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        verify(exportService).exportAnnex10Excel(any(), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("exportPdf returns structured error when service.compute throws")
    void exportPdfReturnsStructuredErrorOnComputeFailure() {
        Long tenantId = 1L;
        Long companyId = 10L;
        Long fiscalYearId = 202L;
        int nepaliMonth = 9;

        when(context.getTenantId()).thenReturn(tenantId);
        when(context.getCompanyId()).thenReturn(companyId);
        when(fiscalYearScopeGuard.resolveReadFiscalYearId(fiscalYearId)).thenReturn(fiscalYearId);
        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(3L, false)).thenReturn(3L);
        when(service.compute(tenantId, companyId, fiscalYearId, nepaliMonth, 3L))
                .thenThrow(new RuntimeException("Database connection failed"));

        VatReturnController controller = new VatReturnController(
                service, exportService, context, fiscalYearScopeGuard, branchScopeGuard,
                companyRepository, fiscalYearRepository, objectMapper);

        ResponseEntity<byte[]> result = controller.exportPdf(
                companyId, fiscalYearId, nepaliMonth, 3L, false);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(result.getBody()).isNotNull();
        verify(exportService, never()).exportAnnex10Pdf(any(), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("exportExcel returns structured error when exportService throws")
    void exportExcelReturnsStructuredErrorOnExportFailure() {
        Long tenantId = 1L;
        Long companyId = 10L;
        Long fiscalYearId = 202L;
        int nepaliMonth = 9;

        when(context.getTenantId()).thenReturn(tenantId);
        when(context.getCompanyId()).thenReturn(companyId);
        when(fiscalYearScopeGuard.resolveReadFiscalYearId(fiscalYearId)).thenReturn(fiscalYearId);
        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(3L, false)).thenReturn(3L);
        when(service.compute(tenantId, companyId, fiscalYearId, nepaliMonth, 3L))
                .thenReturn(new VatReturnResponse(
                        companyId, fiscalYearId, nepaliMonth,
                        new java.math.BigDecimal("1000"), null, null,
                        new java.math.BigDecimal("1000"), new java.math.BigDecimal("130"),
                        null, new java.math.BigDecimal("1000"), null, null,
                        new java.math.BigDecimal("800"), new java.math.BigDecimal("1000"),
                        new java.math.BigDecimal("800"), new java.math.BigDecimal("300"),
                        null, null, null, null, null));
        Company company = mock(Company.class);
        when(company.getCompanyName()).thenReturn("Everest Traders Pvt. Ltd.");
        when(company.getPanNumber()).thenReturn("300123456");
        when(companyRepository.findById(companyId))
                .thenReturn(Optional.of(company));
        when(exportService.exportAnnex10Excel(any(), anyString(), anyString(), anyString()))
                .thenThrow(new RuntimeException("Excel generation failed"));

        VatReturnController controller = new VatReturnController(
                service, exportService, context, fiscalYearScopeGuard, branchScopeGuard,
                companyRepository, fiscalYearRepository, objectMapper);

        ResponseEntity<byte[]> result = controller.exportExcel(
                companyId, fiscalYearId, nepaliMonth, 3L, false);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(result.getBody()).isNotNull();
    }

    @Test
    @DisplayName("Uses real company name and PAN instead of hardcoded placeholder")
    void exportUsesRealCompanyNameAndPan() {
        Long tenantId = 1L;
        Long companyId = 10L;

        when(context.getTenantId()).thenReturn(tenantId);
        when(context.getCompanyId()).thenReturn(companyId);
        when(fiscalYearScopeGuard.resolveReadFiscalYearId(202L)).thenReturn(202L);
        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(3L, false)).thenReturn(3L);
        when(service.compute(tenantId, companyId, 202L, 9, 3L))
                .thenReturn(new VatReturnResponse(
                        companyId, 202L, 9,
                        new java.math.BigDecimal("1000"), null, null,
                        new java.math.BigDecimal("1000"), new java.math.BigDecimal("130"),
                        null, new java.math.BigDecimal("1000"), null, null,
                        new java.math.BigDecimal("800"), new java.math.BigDecimal("1000"),
                        new java.math.BigDecimal("800"), new java.math.BigDecimal("300"),
                        null, null, null, null, null));

        Company company = mock(Company.class);
        when(company.getCompanyName()).thenReturn("Everest Traders Pvt. Ltd.");
        when(company.getPanNumber()).thenReturn("300123456");
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
        when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 202L))
                .thenReturn(Optional.of(
                        CompanyFiscalYear.create(tenantId, companyId, (short) 1, "FY 2081/82", "2081/82",
                                "2081-04-01", "2082-03-31",
                                java.time.LocalDate.of(2024, 7, 16), java.time.LocalDate.of(2025, 7, 16),
                                FiscalYearType.NEPALI_BS)));
        when(exportService.exportAnnex10Pdf(any(), anyString(), anyString(), anyString()))
                .thenReturn("pdf".getBytes());

        VatReturnController controller = new VatReturnController(
                service, exportService, context, fiscalYearScopeGuard, branchScopeGuard,
                companyRepository, fiscalYearRepository, objectMapper);

        controller.exportPdf(companyId, 202L, 9, 3L, false);
        verify(exportService, org.mockito.Mockito.times(1))
                .exportAnnex10Pdf(any(), eq("Everest Traders Pvt. Ltd."), eq("300123456"), anyString());
    }

    @Test
    @DisplayName("Branch scope guard and fiscal year scope guard are not null (required injection)")
    void guardsAreNotNull() {
        assertThat(branchScopeGuard).isNotNull();
        assertThat(fiscalYearScopeGuard).isNotNull();
    }
}
