package com.erp.business.finance.controller;

import com.erp.business.finance.domain.SubledgerType;
import com.erp.business.finance.dto.ArApAgingReportResponse;
import com.erp.business.finance.dto.BalanceSheetResponse;
import com.erp.business.finance.dto.CashFlowStatementResponse;
import com.erp.business.finance.dto.ControlAccountReconciliationResponse;
import com.erp.business.finance.dto.ProfitLossResponse;
import com.erp.business.finance.dto.TrialBalanceResponse;
import com.erp.business.finance.export.FinancialReportExportService;
import com.erp.business.finance.service.FinancialReportService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/finance/reports")
@RequiredArgsConstructor
@RequiresModule("FINANCE")
public class FinancialReportController {

    private final FinancialReportService reportService;
    private final FinancialReportExportService exportService;
    private final BusinessContextAccessor context;

    @GetMapping("/trial-balance")
    public ResponseEntity<TrialBalanceResponse> getTrialBalance(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false, defaultValue = "false") boolean consolidated
    ) {
        return ResponseEntity.ok(reportService.generateTrialBalance(
                context.getTenantId(), context.getCompanyId(), branchId, reportFiscalYear(companyId, fiscalYearId), asOfDate, consolidated));
    }

    @GetMapping("/trial-balance/export/excel")
    public ResponseEntity<byte[]> exportTrialBalanceExcel(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false, defaultValue = "false") boolean consolidated
    ) {
        TrialBalanceResponse data = reportService.generateTrialBalance(
                context.getTenantId(), context.getCompanyId(), branchId, reportFiscalYear(companyId, fiscalYearId), asOfDate, consolidated);
        byte[] bytes = exportService.exportTrialBalanceExcel(data, "Company " + context.getCompanyId(), "");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=trial-balance.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    @GetMapping("/trial-balance/export/pdf")
    public ResponseEntity<byte[]> exportTrialBalancePdf(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false, defaultValue = "false") boolean consolidated
    ) {
        TrialBalanceResponse data = reportService.generateTrialBalance(
                context.getTenantId(), context.getCompanyId(), branchId, reportFiscalYear(companyId, fiscalYearId), asOfDate, consolidated);
        byte[] bytes = exportService.exportTrialBalancePdf(data, "Company " + context.getCompanyId(), "");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=trial-balance.pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }

    @GetMapping("/profit-loss")
    public ResponseEntity<ProfitLossResponse> getProfitLoss(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false, defaultValue = "false") boolean consolidated
    ) {
        return ResponseEntity.ok(reportService.generateProfitAndLoss(
                context.getTenantId(), context.getCompanyId(), branchId, reportFiscalYear(companyId, fiscalYearId), fromDate, toDate, consolidated));
    }

    @GetMapping("/profit-loss/export/excel")
    public ResponseEntity<byte[]> exportProfitLossExcel(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false, defaultValue = "false") boolean consolidated
    ) {
        ProfitLossResponse data = reportService.generateProfitAndLoss(
                context.getTenantId(), context.getCompanyId(), branchId, reportFiscalYear(companyId, fiscalYearId), fromDate, toDate, consolidated);
        byte[] bytes = exportService.exportProfitLossExcel(data, "Company " + context.getCompanyId(), "");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=profit-and-loss.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    @GetMapping("/profit-loss/export/pdf")
    public ResponseEntity<byte[]> exportProfitLossPdf(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false, defaultValue = "false") boolean consolidated
    ) {
        ProfitLossResponse data = reportService.generateProfitAndLoss(
                context.getTenantId(), context.getCompanyId(), branchId, reportFiscalYear(companyId, fiscalYearId), fromDate, toDate, consolidated);
        byte[] bytes = exportService.exportProfitLossPdf(data, "Company " + context.getCompanyId(), "");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=profit-and-loss.pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }

    @GetMapping("/balance-sheet")
    public ResponseEntity<BalanceSheetResponse> getBalanceSheet(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false, defaultValue = "false") boolean consolidated
    ) {
        return ResponseEntity.ok(reportService.generateBalanceSheet(
                context.getTenantId(), context.getCompanyId(), branchId, reportFiscalYear(companyId, fiscalYearId), asOfDate, consolidated));
    }

    @GetMapping("/balance-sheet/export/excel")
    public ResponseEntity<byte[]> exportBalanceSheetExcel(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false, defaultValue = "false") boolean consolidated
    ) {
        BalanceSheetResponse data = reportService.generateBalanceSheet(
                context.getTenantId(), context.getCompanyId(), branchId, reportFiscalYear(companyId, fiscalYearId), asOfDate, consolidated);
        byte[] bytes = exportService.exportBalanceSheetExcel(data, "Company " + context.getCompanyId(), "");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=balance-sheet.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    @GetMapping("/balance-sheet/export/pdf")
    public ResponseEntity<byte[]> exportBalanceSheetPdf(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false, defaultValue = "false") boolean consolidated
    ) {
        BalanceSheetResponse data = reportService.generateBalanceSheet(
                context.getTenantId(), context.getCompanyId(), branchId, reportFiscalYear(companyId, fiscalYearId), asOfDate, consolidated);
        byte[] bytes = exportService.exportBalanceSheetPdf(data, "Company " + context.getCompanyId(), "");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=balance-sheet.pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }

    @GetMapping("/cash-flow")
    public ResponseEntity<CashFlowStatementResponse> getCashFlowStatement(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long fiscalYearId,
            @RequestParam(required = false, defaultValue = "false") boolean consolidated
    ) {
        return ResponseEntity.ok(reportService.generateCashFlowStatement(
                context.getTenantId(), context.getCompanyId(), branchId, reportFiscalYear(companyId, fiscalYearId), fromDate, toDate, consolidated));
    }

    private Long reportFiscalYear(Long requestedCompanyId, Long requestedFiscalYearId) {
        Long activeCompanyId = context.getCompanyId();
        if (requestedCompanyId != null && !requestedCompanyId.equals(activeCompanyId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Company scope does not match the active company");
        }
        Long activeFiscalYearId = context.getFiscalYearId();
        if (requestedFiscalYearId != null && !requestedFiscalYearId.equals(activeFiscalYearId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Fiscal year scope does not match the active fiscal year");
        }
        return activeFiscalYearId;
    }

    @GetMapping("/aging")
    public ResponseEntity<ArApAgingReportResponse> getAgingReport(
            @RequestParam(required = false, defaultValue = "CUSTOMER") SubledgerType subledgerType,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate
    ) {
        return ResponseEntity.ok(reportService.generateAgingReport(
                context.getTenantId(), context.getCompanyId(), subledgerType, branchId, asOfDate));
    }

    @GetMapping("/aging/receivables")
    public ResponseEntity<ArApAgingReportResponse> getAgedReceivables(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate
    ) {
        return ResponseEntity.ok(reportService.generateAgingReport(
                context.getTenantId(), context.getCompanyId(), SubledgerType.CUSTOMER, branchId, asOfDate));
    }

    @GetMapping("/aging/payables")
    public ResponseEntity<ArApAgingReportResponse> getAgedPayables(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate
    ) {
        return ResponseEntity.ok(reportService.generateAgingReport(
                context.getTenantId(), context.getCompanyId(), SubledgerType.SUPPLIER, branchId, asOfDate));
    }

    @GetMapping("/control-account-reconciliation")
    public ResponseEntity<ControlAccountReconciliationResponse> getControlAccountReconciliation(
            @RequestParam(required = false, defaultValue = "CUSTOMER") SubledgerType subledgerType,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate
    ) {
        return ResponseEntity.ok(reportService.reconcileControlAccount(
                context.getTenantId(), context.getCompanyId(), subledgerType, branchId, asOfDate));
    }
}

