package com.erp.business.reports.vat.annex10;

import com.erp.business.reports.export.VatReportExportService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports/vat/annex-10")
@RequiredArgsConstructor
@RequiresModule("REPORTS")
public class VatReturnController {

    private final VatReturnService service;
    private final VatReportExportService exportService;
    private final BusinessContextAccessor context;

    @GetMapping
    public ResponseEntity<VatReturnResponse> get(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam int nepaliMonth) {
        Long tenantId = context.getTenantId();
        Long cid = companyId != null ? companyId : context.getCompanyId();
        Long fy = fiscalYearId != null ? fiscalYearId : context.getFiscalYearId();
        return ResponseEntity.ok(service.compute(tenantId, cid, fy, nepaliMonth));
    }

    @GetMapping("/export/excel")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam int nepaliMonth) {
        Long tenantId = context.getTenantId();
        Long cid = companyId != null ? companyId : context.getCompanyId();
        Long fy = fiscalYearId != null ? fiscalYearId : context.getFiscalYearId();
        VatReturnResponse response = service.compute(tenantId, cid, fy, nepaliMonth);
        byte[] bytes = exportService.exportAnnex10Excel(response, "Company " + cid, "", "FY " + fy);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=annex-10-vat-return.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    @GetMapping({"/export/pdf", "/export-pdf"})
    public ResponseEntity<byte[]> exportPdf(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam int nepaliMonth) {
        Long tenantId = context.getTenantId();
        Long cid = companyId != null ? companyId : context.getCompanyId();
        Long fy = fiscalYearId != null ? fiscalYearId : context.getFiscalYearId();
        VatReturnResponse response = service.compute(tenantId, cid, fy, nepaliMonth);
        byte[] bytes = exportService.exportAnnex10Pdf(response, "Company " + cid, "", "FY " + fy);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=annex-10-vat-return.pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }
}
