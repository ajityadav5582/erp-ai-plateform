package com.erp.business.procurement.analytics;

import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.ProcurementExceptionsResponse;
import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.ProcurementTrendAnalyticsResponse;
import com.erp.business.procurement.analytics.dto.ProcurementBreakdownDto.ProcurementBreakdownsResponse;
import com.erp.business.procurement.analytics.dto.ProcurementIntelligenceDto.ProcurementIntelligenceResponse;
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

/**
 * Analytical trends and operational exception endpoints for the Procurement Dashboard.
 */
@RestController
@RequestMapping("/api/v1/procurement/analytics")
@RequiredArgsConstructor
@RequiresModule("PROCUREMENT")
public class ProcurementAnalyticsController {

    private final ProcurementAnalyticsService analyticsService;
    private final ProcurementBreakdownService breakdownService;
    private final ProcurementIntelligenceService intelligenceService;
    private final BusinessContextAccessor context;

    @GetMapping("/trends")
    public ResponseEntity<ProcurementTrendAnalyticsResponse> getTrends(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "BS_MONTH") AnalyticsGranularity granularity,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean companyWide,
            @RequestParam(required = false) String currency
    ) {
        return ResponseEntity.ok(analyticsService.getTrendAnalytics(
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
    public ResponseEntity<ProcurementExceptionsResponse> getExceptions(
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean companyWide,
            @RequestParam(defaultValue = "10") int limit
    ) {
        return ResponseEntity.ok(analyticsService.getExceptions(
                context.getTenantId(),
                context.getCompanyId(),
                branchId,
                companyWide,
                limit
        ));
    }

    @GetMapping("/breakdowns")
    public ResponseEntity<ProcurementBreakdownsResponse> getBreakdowns(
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
    public ResponseEntity<ProcurementIntelligenceResponse> getIntelligence(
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
