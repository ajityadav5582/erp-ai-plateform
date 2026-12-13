package com.erpai.integration.ird.config;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.ForbiddenException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Enforces authenticated tenant and company isolation across integration endpoints
 * without breaking multi-company admin drawers that pass an explicit {@code companyId}.
 */
@Component
@RequiredArgsConstructor
public class IntegrationAccessGuard {

    private final BusinessContextAccessor context;

    /**
     * Resolves the authenticated tenant ID and rejects any client-supplied
     * {@code tenantId} that attempts to access another tenant.
     */
    public Long resolveTenantId(Long requestedTenantId) {
        Long authenticatedTenantId = context.getTenantId();
        if (requestedTenantId != null && !requestedTenantId.equals(authenticatedTenantId)) {
            throw new ForbiddenException("Access denied for requested tenant");
        }
        return authenticatedTenantId;
    }

    /**
     * Validates that the caller is permitted to operate on {@code companyId}.
     * Non-admin callers are pinned to their active {@code X-Company-Id} selection.
     */
    public Long requireAuthorizedCompanyId(Long companyId) {
        if (companyId == null || companyId <= 0) {
            throw new IllegalArgumentException("Valid companyId is required");
        }
        if (!context.isAnyAdmin()) {
            Long activeCompanyId = context.getCompanyId();
            if (!companyId.equals(activeCompanyId)) {
                throw new ForbiddenException("Access denied for company " + companyId);
            }
        }
        return companyId;
    }
}
