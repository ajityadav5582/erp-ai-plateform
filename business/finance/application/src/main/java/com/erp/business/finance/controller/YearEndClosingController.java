package com.erp.business.finance.controller;

import com.erp.business.finance.dto.ExecuteYearEndClosingRequest;
import com.erp.business.finance.dto.YearEndClosingPreviewResponse;
import com.erp.business.finance.dto.YearEndClosingResultResponse;
import com.erp.business.finance.service.YearEndClosingService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for Year-End Closing and Balance Rollover (आर्थिक वर्ष अन्त्य हिसाब मिलान).
 */
@RestController
@RequestMapping("/api/v1/finance/year-end-closing")
@RequiredArgsConstructor
@RequiresModule("FINANCE")
public class YearEndClosingController {

    private final YearEndClosingService closingService;
    private final BusinessContextAccessor context;

    @GetMapping("/preview")
    public ResponseEntity<YearEndClosingPreviewResponse> previewClosing(@RequestParam("fiscalYearId") Long fiscalYearId) {
        return ResponseEntity.ok(closingService.previewClosing(
                context.getTenantId(), context.getCompanyId(), fiscalYearId));
    }

    @PostMapping("/execute")
    public ResponseEntity<YearEndClosingResultResponse> executeClosing(
            @Valid @RequestBody ExecuteYearEndClosingRequest request,
            Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(closingService.executeClosing(
                context.getTenantId(), context.getCompanyId(), request, actor));
    }
}

