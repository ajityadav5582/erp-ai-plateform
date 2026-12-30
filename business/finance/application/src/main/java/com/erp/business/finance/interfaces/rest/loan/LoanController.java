package com.erp.business.finance.interfaces.rest.loan;

import com.erp.business.finance.application.loan.LoanService;
import com.erp.business.finance.application.loan.dto.CancelLoanPaymentRequest;
import com.erp.business.finance.application.loan.dto.ChangeLoanRateRequest;
import com.erp.business.finance.application.loan.dto.CreateLoanRequest;
import com.erp.business.finance.application.loan.dto.LoanDetailResponse;
import com.erp.business.finance.application.loan.dto.LoanListResponse;
import com.erp.business.finance.application.loan.dto.LoanPaymentResponse;
import com.erp.business.finance.application.loan.dto.LoanResponse;
import com.erp.business.finance.application.loan.dto.RecordLoanPaymentRequest;
import com.erp.business.finance.domain.loan.LoanStatus;
import com.erp.business.finance.domain.loan.LoanType;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/finance/loans")
@RequiredArgsConstructor
@RequiresModule("FINANCE")
public class LoanController {

    private final LoanService loanService;
    private final BusinessContextAccessor context;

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

    @GetMapping("/{id}")
    public ResponseEntity<LoanDetailResponse> getLoanDetail(@PathVariable Long id) {
        return ResponseEntity.ok(loanService.getLoanDetail(
                context.getTenantId(),
                context.getCompanyId(),
                id
        ));
    }

    @PostMapping("/{id}/payments")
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

    @PostMapping("/{id}/payments/{paymentId}/cancel")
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

    @PostMapping("/{id}/change-rate")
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

    @PostMapping("/{id}/close")
    public ResponseEntity<LoanResponse> closeLoan(@PathVariable Long id) {
        return ResponseEntity.ok(loanService.closeLoan(
                context.getTenantId(),
                context.getCompanyId(),
                id,
                context.getUserId()
        ));
    }
}

