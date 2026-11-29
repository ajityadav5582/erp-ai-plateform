package com.erp.business.pos.audit.inspector;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/pos/auditor")
@RequiresModule("POS")
public class AuditorController {

    private final AuditorService service;
    private final BusinessContextAccessor context;

    public AuditorController(AuditorService service, BusinessContextAccessor context) {
        this.service = service;
        this.context = context;
    }

    @GetMapping("/bills")
    public Map<String, Object> bills(@RequestParam(required = false) Long companyId,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.bills(resolveCompanyId(companyId), from, to);
    }

    @GetMapping("/voids")
    public List<Map<String, Object>> voids(@RequestParam(required = false) Long companyId,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.voids(resolveCompanyId(companyId), from, to);
    }

    @GetMapping("/audit-trail")
    public List<Map<String, Object>> auditTrail(@RequestParam(required = false) Long companyId,
                                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.auditTrail(resolveCompanyId(companyId), from, to);
    }

    @GetMapping("/cbms-logs")
    public List<Map<String, Object>> cbmsLogs(@RequestParam(required = false) Long companyId,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.cbmsLogs(resolveCompanyId(companyId), from, to);
    }

    @GetMapping("/dossier")
    public ResponseEntity<byte[]> dossier(@RequestParam(required = false) Long companyId,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) throws Exception {
        byte[] zip = service.dossier(resolveCompanyId(companyId), from, to);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"tax-inspector-dossier.zip\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(zip);
    }

    private Long resolveCompanyId(Long requestedCompanyId) {
        Long sessionCompanyId = context.getCompanyId();
        if (sessionCompanyId != null && requestedCompanyId != null && !sessionCompanyId.equals(requestedCompanyId)) {
            throw new IllegalArgumentException("Requested companyId does not match authenticated session company");
        }
        return sessionCompanyId != null ? sessionCompanyId : requestedCompanyId;
    }
}
