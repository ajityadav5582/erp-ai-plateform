package com.erp.platform.security.async;

import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.TenantContext;
import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Map;

/**
 * Propagates request-scoped tenancy, branch, security, and MDC contexts across
 * {@code @Async} executor boundaries, restoring any prior thread state in a
 * {@code finally} block so pooled threads and {@code CallerRunsPolicy} callers
 * never leak or lose context.
 */
public class ContextPropagatingTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        final String tenantId = TenantContext.getTenantId();
        final RequestContextSnapshot reqSnapshot = RequestContextSnapshot.capture();
        final BranchContext.BranchSnapshot branchSnapshot = BranchContext.getSnapshot();
        final BranchContext.BranchScope branchScope = BranchContext.getScope();
        final Long branchId = BranchContext.getBranchId();
        final SecurityContext securityContext = SecurityContextHolder.getContext();
        final Map<String, String> mdcContext = MDC.getCopyOfContextMap();

        return () -> {
            final String prevTenantId = TenantContext.getTenantId();
            final RequestContextSnapshot prevReq = RequestContextSnapshot.capture();
            final BranchContext.BranchSnapshot prevBranchSnapshot = BranchContext.getSnapshot();
            final BranchContext.BranchScope prevBranchScope = BranchContext.getScope();
            final Long prevBranchId = BranchContext.getBranchId();
            final SecurityContext prevSecurity = SecurityContextHolder.getContext();
            final Map<String, String> prevMdc = MDC.getCopyOfContextMap();

            try {
                applyTenant(tenantId);
                reqSnapshot.apply();
                applyBranch(branchSnapshot, branchScope, branchId);
                if (securityContext != null && securityContext.getAuthentication() != null) {
                    SecurityContextHolder.setContext(securityContext);
                } else {
                    SecurityContextHolder.clearContext();
                }
                if (mdcContext != null) {
                    MDC.setContextMap(mdcContext);
                } else {
                    MDC.clear();
                }

                runnable.run();
            } finally {
                applyTenant(prevTenantId);
                prevReq.apply();
                applyBranch(prevBranchSnapshot, prevBranchScope, prevBranchId);
                if (prevSecurity != null && prevSecurity.getAuthentication() != null) {
                    SecurityContextHolder.setContext(prevSecurity);
                } else {
                    SecurityContextHolder.clearContext();
                }
                if (prevMdc != null) {
                    MDC.setContextMap(prevMdc);
                } else {
                    MDC.clear();
                }
            }
        };
    }

    private static void applyTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            TenantContext.clear();
        } else {
            TenantContext.setTenantId(tenantId);
        }
    }

    private static void applyBranch(
            BranchContext.BranchSnapshot snapshot,
            BranchContext.BranchScope scope,
            Long branchId) {
        BranchContext.clear();
        if (snapshot != null) {
            BranchContext.setSnapshot(snapshot);
        } else if (scope != null) {
            BranchContext.setScope(scope);
        } else if (branchId != null) {
            BranchContext.setBranchId(branchId);
        }
    }

    private record RequestContextSnapshot(
            String requestId,
            String correlationId,
            String userId,
            String tenantId,
            String companyId,
            String fiscalYearId,
            String clientIp,
            String userAgent
    ) {
        static RequestContextSnapshot capture() {
            return new RequestContextSnapshot(
                    RequestContext.getRequestId(),
                    RequestContext.getCorrelationId(),
                    RequestContext.getUserId(),
                    RequestContext.getTenantId(),
                    RequestContext.getCompanyId(),
                    RequestContext.getFiscalYearId(),
                    RequestContext.getClientIp(),
                    RequestContext.getUserAgent()
            );
        }

        void apply() {
            if (requestId == null && correlationId == null && userId == null
                    && tenantId == null && companyId == null && fiscalYearId == null
                    && clientIp == null && userAgent == null) {
                RequestContext.clear();
                return;
            }
            RequestContext.setRequestId(requestId);
            RequestContext.setCorrelationId(correlationId);
            RequestContext.setUserId(userId);
            RequestContext.setTenantId(tenantId);
            RequestContext.setCompanyId(companyId);
            RequestContext.setFiscalYearId(fiscalYearId);
            RequestContext.setClientIp(clientIp);
            RequestContext.setUserAgent(userAgent);
        }
    }
}
