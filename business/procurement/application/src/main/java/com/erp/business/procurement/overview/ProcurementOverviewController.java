package com.erp.business.procurement.overview;

import com.erp.business.procurement.overview.dto.ProcurementOverviewResponse;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.security.annotation.RequiresModule;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Aggregated overview endpoint for the Procurement landing dashboard.
 */
@RestController
@RequestMapping("/api/v1/procurement/overview-summary")
@RequiredArgsConstructor
@RequiresModule("PROCUREMENT")
public class ProcurementOverviewController {

    private final ProcurementOverviewService overviewService;
    private final BusinessContextAccessor context;

    @GetMapping
    public ResponseEntity<ProcurementOverviewResponse> getSummary(
            @RequestParam(required = false) Long branchId) {
        return ResponseEntity.ok(
                overviewService.getOverviewSummary(context.getTenantId(), context.getCompanyId(), branchId));
    }
}
