package com.erp.business.finance.controller;

import com.erp.business.finance.domain.JournalVoucherStatus;
import com.erp.business.finance.domain.JournalVoucherType;
import com.erp.business.finance.dto.CreateJournalVoucherRequest;
import com.erp.business.finance.dto.JournalVoucherResponse;
import com.erp.business.finance.dto.ReverseVoucherRequest;
import com.erp.business.finance.service.JournalVoucherService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/finance/journal-vouchers")
@RequiredArgsConstructor
@RequiresModule("FINANCE")
public class JournalVoucherController {

    private final JournalVoucherService voucherService;
    private final BusinessContextAccessor context;

    @PostMapping
    public ResponseEntity<JournalVoucherResponse> createVoucher(
            @Valid @RequestBody CreateJournalVoucherRequest request,
            @RequestParam(required = false) Boolean postImmediately
    ) {
        boolean shouldPost = Boolean.TRUE.equals(postImmediately) || Boolean.TRUE.equals(request.postImmediately());
        CreateJournalVoucherRequest effectiveRequest = shouldPost && !Boolean.TRUE.equals(request.postImmediately())
                ? new CreateJournalVoucherRequest(
                        request.voucherType(), request.voucherDate(), request.fiscalYearId(), request.branchId(),
                        request.narration(), request.sourceModule(), request.sourceReference(),
                        request.lines(), true)
                : request;
        JournalVoucherResponse response = voucherService.createVoucher(
                context.getTenantId(), context.getCompanyId(), effectiveRequest, context.getUserId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/{id}/post")
    public ResponseEntity<JournalVoucherResponse> postVoucher(@PathVariable Long id) {
        return ResponseEntity.ok(voucherService.postVoucher(
                context.getTenantId(), context.getCompanyId(), id, context.getUserId()));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<JournalVoucherResponse> cancelVoucher(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        String reason = body != null ? body.get("reason") : "Cancelled by user";
        return ResponseEntity.ok(voucherService.cancelVoucher(
                context.getTenantId(), context.getCompanyId(), id, reason, context.getUserId()));
    }

    @PostMapping("/{id}/reverse")
    public ResponseEntity<JournalVoucherResponse> reverseVoucher(
            @PathVariable Long id,
            @Valid @RequestBody ReverseVoucherRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                voucherService.reverseVoucher(context.getTenantId(), context.getCompanyId(), id, request, context.getUserId()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<JournalVoucherResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(voucherService.getById(
                context.getTenantId(), context.getCompanyId(), id));
    }

    @GetMapping
    public ResponseEntity<Page<JournalVoucherResponse>> findVouchers(
            @RequestParam(required = false) JournalVoucherType voucherType,
            @RequestParam(required = false) JournalVoucherStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String sourceModule,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(voucherService.findVouchers(
                context.getTenantId(), context.getCompanyId(), voucherType, status, fromDate, toDate, sourceModule, pageable));
    }
}

