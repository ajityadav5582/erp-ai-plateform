package com.erp.business.pos.analytics;

import com.erp.business.pos.analytics.dto.PosAnalyticsDto.PosAnalyticsGranularity;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.PosExceptionsResponse;
import com.erp.business.pos.analytics.dto.PosAnalyticsDto.PosTrendAnalyticsResponse;
import com.erp.business.pos.analytics.dto.PosBreakdownDto.PosBreakdownsResponse;
import com.erp.business.pos.analytics.dto.PosIntelligenceDto.PosIntelligenceResponse;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/pos/analytics")
@RequiredArgsConstructor
@RequiresModule("POS")
public class PosAnalyticsController {

    private final PosAnalyticsService service;
    private final PosBreakdownService breakdownService;
    private final PosIntelligenceService intelligenceService;
    private final BusinessContextAccessor context;

    @GetMapping("/trends")
    public ResponseEntity<PosTrendAnalyticsResponse> getTrends(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "DAY") PosAnalyticsGranularity granularity,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean companyWide,
            @RequestParam(required = false) String currency
    ) {
        return ResponseEntity.ok(service.getTrendAnalytics(
                context.getTenantId(),
                context.getCompanyId(),
                from,
                to,
                granularity,
                branchId,
                companyWide,
                currency
        ));
    }

    @GetMapping("/exceptions")
    public ResponseEntity<PosExceptionsResponse> getExceptions(
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean companyWide,
            @RequestParam(defaultValue = "10") int limit
    ) {
        return ResponseEntity.ok(service.getExceptions(
                context.getTenantId(),
                context.getCompanyId(),
                branchId,
                companyWide,
                limit
        ));
    }

    @GetMapping("/breakdowns")
    public ResponseEntity<PosBreakdownsResponse> getBreakdowns(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean companyWide,
            @RequestParam(required = false) String currency,
            @RequestParam(defaultValue = "10") int limit
    ) {
        return ResponseEntity.ok(breakdownService.getBreakdowns(
                context.getTenantId(),
                context.getCompanyId(),
                from,
                to,
                branchId,
                companyWide,
                currency,
                limit
        ));
    }

    @GetMapping("/intelligence")
    public ResponseEntity<PosIntelligenceResponse> getIntelligence(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean companyWide,
            @RequestParam(required = false) String currency,
            @RequestParam(defaultValue = "10") int limit
    ) {
        return ResponseEntity.ok(intelligenceService.getIntelligence(
                context.getTenantId(),
                context.getCompanyId(),
                from,
                to,
                branchId,
                companyWide,
                currency,
                limit
        ));
    }
}
