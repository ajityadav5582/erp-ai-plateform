package com.erp.business.finance.interfaces.rest.cheque;

import com.erp.business.finance.application.cheque.ChequePrintDtos.ChequePrintTemplateResponse;
import com.erp.business.finance.application.cheque.ChequePrintDtos.SaveChequeTemplateRequest;
import com.erp.business.finance.application.cheque.ChequePrintService;
import com.erp.business.finance.shared.security.FinancePermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * REST endpoints for Cheque Printing templates, calibration preview, and PDC cheque PDF output.
 */
@RestController
@RequestMapping("/api/v1/finance/cheques")
@RequiredArgsConstructor
@RequiresModule("FINANCE")
public class ChequePrintController {

    private final ChequePrintService chequePrintService;
    private final BusinessContextAccessor context;

    @GetMapping("/templates")
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public ResponseEntity<List<ChequePrintTemplateResponse>> listTemplates() {
        return ResponseEntity.ok(chequePrintService.listTemplates(context.getTenantId(), context.getCompanyId()));
    }

    @PostMapping("/templates")
    @RequiresPermission(FinancePermissions.FINANCE_CREATE)
    public ResponseEntity<ChequePrintTemplateResponse> createTemplate(
            @Valid @RequestBody SaveChequeTemplateRequest request
    ) {
        ChequePrintTemplateResponse created = chequePrintService.createTemplate(
                context.getTenantId(), context.getCompanyId(), request, context.getUserId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/templates/{id:\\d+}")
    @RequiresPermission(FinancePermissions.FINANCE_UPDATE)
    public ResponseEntity<ChequePrintTemplateResponse> updateTemplate(
            @PathVariable("id") Long id,
            @Valid @RequestBody SaveChequeTemplateRequest request
    ) {
        return ResponseEntity.ok(chequePrintService.updateTemplate(
                context.getTenantId(), context.getCompanyId(), id, request, context.getUserId()));
    }

    @PostMapping("/templates/{id:\\d+}/default")
    @RequiresPermission(FinancePermissions.FINANCE_UPDATE)
    public ResponseEntity<ChequePrintTemplateResponse> setDefaultTemplate(@PathVariable("id") Long id) {
        return ResponseEntity.ok(chequePrintService.setDefaultTemplate(
                context.getTenantId(), context.getCompanyId(), id, context.getUserId()));
    }

    @GetMapping("/pdc/{id:\\d+}/print-pdf")
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public ResponseEntity<byte[]> printPdcChequePdf(
            @PathVariable("id") Long id,
            @RequestParam(name = "templateId", required = false) Long templateId,
            @RequestParam(name = "acPayee", required = false, defaultValue = "true") Boolean acPayee,
            @RequestParam(name = "payee", required = false) String payee
    ) {
        byte[] pdf = chequePrintService.printPdcChequePdf(
                context.getTenantId(), context.getCompanyId(),
                id, templateId, acPayee, payee, context.getUserId());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"cheque-pdc-" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @GetMapping("/preview-pdf")
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public ResponseEntity<byte[]> previewPdf(
            @RequestParam(name = "templateId", required = false) Long templateId,
            @RequestParam(name = "payee", required = false) String payee,
            @RequestParam(name = "amount", required = false) BigDecimal amount,
            @RequestParam(name = "date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(name = "acPayee", required = false, defaultValue = "true") Boolean acPayee
    ) {
        byte[] pdf = chequePrintService.generatePreviewPdf(
                context.getTenantId(), context.getCompanyId(),
                templateId, payee, amount, date, acPayee);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"cheque-calibration-preview.pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
