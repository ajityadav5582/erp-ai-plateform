package com.erp.business.finance.interfaces.rest.loan;

import com.erp.business.finance.application.loan.LoanExportService;
import com.erp.business.finance.application.loan.LoanService;
import com.erp.business.finance.application.loan.dto.BookYearEndInterestRequest;
import com.erp.business.finance.application.loan.dto.CancelLoanPaymentRequest;
import com.erp.business.finance.application.loan.dto.ChangeLoanRateRequest;
import com.erp.business.finance.application.loan.dto.CreateLoanRequest;
import com.erp.business.finance.application.loan.dto.LoanDetailResponse;
import com.erp.business.finance.application.loan.dto.LoanListResponse;
import com.erp.business.finance.application.loan.dto.LoanPaymentResponse;
import com.erp.business.finance.application.loan.dto.LoanResponse;
import com.erp.business.finance.application.loan.dto.LoanStatementResponse;
import com.erp.business.finance.application.loan.dto.LoansSummaryReportResponse;
import com.erp.business.finance.application.loan.dto.RecordLoanPaymentRequest;
import com.erp.business.finance.application.loan.dto.UpdateLoanRequest;
import com.erp.business.finance.application.loan.dto.YearEndInterestPreviewResponse;
import com.erp.business.finance.domain.loan.LoanStatus;
import com.erp.business.finance.domain.loan.LoanType;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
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

@RestController
@RequestMapping("/api/v1/finance/loans")
@RequiredArgsConstructor
@RequiresModule("FINANCE")
public class LoanController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final LoanService loanService;
    private final BusinessContextAccessor context;

    private LoanExportService exportService;

    @Autowired(required = false)
    public void setExportService(LoanExportService exportService) {
        this.exportService = exportService;
    }

    @PostMapping({"", "/"})
    public ResponseEntity<LoanResponse> createLoan(@Valid @RequestBody CreateLoanRequest request) {
        LoanResponse response = loanService.createLoan(
                context.getTenantId(),
                context.getCompanyId(),
                request,
                context.getUserId()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping({"", "/"})
    public ResponseEntity<LoanListResponse> listLoans(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) LoanStatus status,
            @RequestParam(required = false) LoanType loanType
    ) {
        return ResponseEntity.ok(loanService.listLoans(
                context.getTenantId(),
                context.getCompanyId(),
                branchId,
                status,
                loanType
        ));
    }

    @GetMapping("/year-end-interest")
    public ResponseEntity<YearEndInterestPreviewResponse> getYearEndInterest(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) Long fiscalYearId
    ) {
        return ResponseEntity.ok(loanService.getYearEndInterestPreview(
                context.getTenantId(),
                context.getCompanyId(),
                branchId,
                fiscalYearId
        ));
    }

    @PostMapping("/year-end-interest/book")
    public ResponseEntity<YearEndInterestPreviewResponse> bookYearEndInterest(
            @RequestParam(required = false) Long branchId,
            @Valid @RequestBody BookYearEndInterestRequest request
    ) {
        return ResponseEntity.ok(loanService.bookYearEndInterest(
                context.getTenantId(),
                context.getCompanyId(),
                branchId,
                request,
                context.getUserId()
        ));
    }

    @GetMapping("/report")
    public ResponseEntity<LoansSummaryReportResponse> getLoansReport(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) Long fiscalYearId
    ) {
        return ResponseEntity.ok(loanService.getLoansSummaryReport(
                context.getTenantId(),
                context.getCompanyId(),
                branchId,
                fiscalYearId
        ));
    }

    @GetMapping("/report/export/excel")
    public ResponseEntity<byte[]> exportLoansReportExcel(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) Long fiscalYearId
    ) {
        LoansSummaryReportResponse report = loanService.getLoansSummaryReport(
                context.getTenantId(), context.getCompanyId(), branchId, fiscalYearId);
        LoanExportService svc = exportService != null ? exportService : new LoanExportService();
        byte[] bytes = svc.exportLoansSummaryExcel(report);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=loans-summary-report.xlsx")
                .contentType(XLSX_MEDIA_TYPE)
                .body(bytes);
    }

    @GetMapping("/{id:\\d+}")
    public ResponseEntity<LoanDetailResponse> getLoanDetail(@PathVariable Long id) {
        return ResponseEntity.ok(loanService.getLoanDetail(
                context.getTenantId(),
                context.getCompanyId(),
                id
        ));
    }

    @PutMapping("/{id:\\d+}")
    public ResponseEntity<LoanResponse> updateLoan(
            @PathVariable Long id,
            @Valid @RequestBody UpdateLoanRequest request
    ) {
        return ResponseEntity.ok(loanService.updateLoan(
                context.getTenantId(),
                context.getCompanyId(),
                id,
                request,
                context.getUserId()
        ));
    }

    @PostMapping("/{id:\\d+}/payments")
    public ResponseEntity<LoanPaymentResponse> recordPayment(
            @PathVariable Long id,
            @Valid @RequestBody RecordLoanPaymentRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(loanService.recordPayment(
                context.getTenantId(),
                context.getCompanyId(),
                id,
                request,
                context.getUserId()
        ));
    }

    @PostMapping("/{id:\\d+}/payments/{paymentId:\\d+}/cancel")
    public ResponseEntity<LoanPaymentResponse> cancelPayment(
            @PathVariable Long id,
            @PathVariable Long paymentId,
            @RequestBody(required = false) CancelLoanPaymentRequest request
    ) {
        String reason = request != null ? request.reason() : null;
        return ResponseEntity.ok(loanService.cancelPayment(
                context.getTenantId(),
                context.getCompanyId(),
                id,
                paymentId,
                reason,
                context.getUserId()
        ));
    }

    @PostMapping("/{id:\\d+}/change-rate")
    public ResponseEntity<LoanDetailResponse> changeRate(
            @PathVariable Long id,
            @Valid @RequestBody ChangeLoanRateRequest request
    ) {
        return ResponseEntity.ok(loanService.changeRate(
                context.getTenantId(),
                context.getCompanyId(),
                id,
                request,
                context.getUserId()
        ));
    }

    @PostMapping("/{id:\\d+}/close")
    public ResponseEntity<LoanResponse> closeLoan(@PathVariable Long id) {
        return ResponseEntity.ok(loanService.closeLoan(
                context.getTenantId(),
                context.getCompanyId(),
                id,
                context.getUserId()
        ));
    }

    @GetMapping("/{id:\\d+}/statement")
    public ResponseEntity<LoanStatementResponse> getLoanStatement(
            @PathVariable Long id,
            @RequestParam(required = false) Long fiscalYearId
    ) {
        return ResponseEntity.ok(loanService.getLoanStatement(
                context.getTenantId(),
                context.getCompanyId(),
                id,
                fiscalYearId
        ));
    }

    @GetMapping("/{id:\\d+}/statement/export/excel")
    public ResponseEntity<byte[]> exportLoanStatementExcel(
            @PathVariable Long id,
            @RequestParam(required = false) Long fiscalYearId
    ) {
        LoanStatementResponse statement = loanService.getLoanStatement(
                context.getTenantId(), context.getCompanyId(), id, fiscalYearId);
        LoanExportService svc = exportService != null ? exportService : new LoanExportService();
        byte[] bytes = svc.exportLoanStatementExcel(statement);
        String filename = "loan-statement-" + statement.loanNumber().toLowerCase() + ".xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
                .contentType(XLSX_MEDIA_TYPE)
                .body(bytes);
    }
}

