package com.erp.business.reports.vat.annex10;

import com.erp.business.reports.export.VatReportExportService;
import com.erp.business.reports.shared.ReportBranchSupport;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.identity.application.FiscalYearScopeGuard;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.security.annotation.RequiresModule;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/reports/vat/annex-10")
@RequiresModule("REPORTS")
public class VatReturnController {

    private final VatReturnService service;
    private final VatReportExportService exportService;
    private final BusinessContextAccessor context;
    private final FiscalYearScopeGuard fiscalYearScopeGuard;
    private final BranchScopeGuard branchScopeGuard;
    private final CompanyRepository companyRepository;
    private final CompanyFiscalYearRepository fiscalYearRepository;
    private final ObjectMapper objectMapper;
    private final VatReturnFilingService filingService;

    public VatReturnController(
            VatReturnService service,
            VatReportExportService exportService,
            BusinessContextAccessor context,
            FiscalYearScopeGuard fiscalYearScopeGuard,
            BranchScopeGuard branchScopeGuard,
            CompanyRepository companyRepository,
            CompanyFiscalYearRepository fiscalYearRepository,
            ObjectMapper objectMapper) {
        this(service, exportService, context, fiscalYearScopeGuard, branchScopeGuard,
                companyRepository, fiscalYearRepository, objectMapper, null);
    }

    @Autowired
    public VatReturnController(
            VatReturnService service,
            VatReportExportService exportService,
            BusinessContextAccessor context,
            FiscalYearScopeGuard fiscalYearScopeGuard,
            BranchScopeGuard branchScopeGuard,
            CompanyRepository companyRepository,
            CompanyFiscalYearRepository fiscalYearRepository,
            ObjectMapper objectMapper,
            @Autowired(required = false) VatReturnFilingService filingService) {
        this.service = service;
        this.exportService = exportService;
        this.context = context;
        this.fiscalYearScopeGuard = fiscalYearScopeGuard;
        this.branchScopeGuard = branchScopeGuard;
        this.companyRepository = companyRepository;
        this.fiscalYearRepository = fiscalYearRepository;
        this.objectMapper = objectMapper;
        this.filingService = filingService;
    }

    @GetMapping("/returns")
    public ResponseEntity<List<VatReturnFilingResponse>> listFiledReturns(
            @RequestParam(required = false) Long fiscalYearId) {
        if (filingService == null) {
            return ResponseEntity.ok(List.of());
        }
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        return ResponseEntity.ok(filingService.listFiledReturns(tenantId, companyId, fiscalYearId));
    }

    @PostMapping("/returns")
    public ResponseEntity<VatReturnFilingResponse> recordFiledReturn(
            @Valid @RequestBody RecordVatReturnRequest request) {
        if (filingService == null) {
            throw new IllegalStateException("VAT return filing service is not configured.");
        }
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(filingService.recordFiledReturn(tenantId, companyId, request));
    }

    public ResponseEntity<VatReturnResponse> get(
            Long companyId, Long fiscalYearId, int nepaliMonth, Long branchId) {
        return get(companyId, fiscalYearId, nepaliMonth, branchId, false);
    }

    @GetMapping
    public ResponseEntity<VatReturnResponse> get(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam int nepaliMonth,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean includeAllBranches) {
        Long tenantId = context.getTenantId();
        Long cid = context.getCompanyId();
        Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
        Long fy = fiscalYearScopeGuard.resolveReadFiscalYearId(fiscalYearId);
        return ResponseEntity.ok(service.compute(tenantId, cid, fy, nepaliMonth, resolvedBranchId));
    }

    @GetMapping("/export/excel")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam int nepaliMonth,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean includeAllBranches) {
        try {
            Long tenantId = context.getTenantId();
            Long cid = context.getCompanyId();
            Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
            Long fy = fiscalYearScopeGuard.resolveReadFiscalYearId(fiscalYearId);
            VatReturnResponse response = service.compute(tenantId, cid, fy, nepaliMonth, resolvedBranchId);
            String[] companyInfo = resolveCompanyNameAndPan(cid);
            String fyLabel = resolveFiscalYearLabel(tenantId, cid, fy);
            byte[] bytes = exportService.exportAnnex10Excel(response, companyInfo[0], companyInfo[1], fyLabel);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=annex-10-vat-return.xlsx")
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(bytes);
        } catch (Exception ex) {
            log.error("Failed to generate Annex 10 Excel export", ex);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(errorResponse("Excel export failed: " + ex.getMessage()));
        }
    }

    @GetMapping("/export/pdf")
    public ResponseEntity<byte[]> exportPdf(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam int nepaliMonth,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean includeAllBranches) {
        try {
            Long tenantId = context.getTenantId();
            Long cid = context.getCompanyId();
            Long resolvedBranchId = ReportBranchSupport.resolveBranch(branchScopeGuard, branchId, includeAllBranches);
            Long fy = fiscalYearScopeGuard.resolveReadFiscalYearId(fiscalYearId);
            VatReturnResponse response = service.compute(tenantId, cid, fy, nepaliMonth, resolvedBranchId);
            String[] companyInfo = resolveCompanyNameAndPan(cid);
            String fyLabel = resolveFiscalYearLabel(tenantId, cid, fy);
            byte[] bytes = exportService.exportAnnex10Pdf(response, companyInfo[0], companyInfo[1], fyLabel);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=annex-10-vat-return.pdf")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(bytes);
        } catch (Exception ex) {
            log.error("Failed to generate Annex 10 PDF export", ex);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(errorResponse("PDF export failed: " + ex.getMessage()));
        }
    }

    private String[] resolveCompanyNameAndPan(Long companyId) {
        if (companyId == null) {
            return new String[]{"N/A", "N/A"};
        }
        Company company = companyRepository.findById(companyId)
                .orElse(null);
        String name = company != null ? company.getCompanyName() : "Company " + companyId;
        String pan = company != null && company.getPanNumber() != null ? company.getPanNumber() : "";
        return new String[]{name, pan};
    }

    private String resolveFiscalYearLabel(Long tenantId, Long companyId, Long fiscalYearId) {
        if (fiscalYearRepository != null && fiscalYearId != null) {
            return fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId)
                    .map(CompanyFiscalYear::getCode)
                    .orElse("FY " + fiscalYearId);
        }
        return "FY " + fiscalYearId;
    }

    private byte[] errorResponse(String message) {
        String json = "{\"error\":\"" + message.replace("\"", "\\\"") + "\",\"code\":\"EXPORT_FAILED\"}";
        return json.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(VatReturnController.class);
}
