package com.erp.platform.identity.interfaces.rest.filter;

import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.exception.ApiError;
import com.erp.platform.common.exception.BaseApiException;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.common.tenancy.FiscalYearContext;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.identity.application.IdentityFiscalYearContextResolver;
import com.erp.platform.security.authentication.AuthenticatedUser;
import com.erp.platform.security.context.BusinessContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.time.Instant;
import java.util.Set;

/**
 * Fiscal year scoping filter, analogous to {@link BranchFilter}.
 *
 * <p>Reads {@code X-Fiscal-Year-Id}, validates header syntax ({@code 400 FISCAL_YEAR_ID_INVALID}
 * when malformed), resolves {@code (tenantId, companyId, fiscalYearId)} once per authenticated
 * request into an immutable {@link FiscalYearContext.FiscalYearSnapshot}, and rejects write
 * requests when the active target fiscal year is locked ({@code 409 FISCAL_YEAR_LOCKED}),
 * while permitting explicit historical read selection on {@code GET}/{@code HEAD}/{@code OPTIONS}
 * endpoints.
 */
@Slf4j
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 9)
public class FiscalYearFilter extends OncePerRequestFilter {

    public static final String HEADER_FISCAL_YEAR_ID = "X-Fiscal-Year-Id";

    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    private final IdentityFiscalYearContextResolver fiscalYearContextResolver;
    private final HandlerExceptionResolver handlerExceptionResolver;
    private final ObjectMapper objectMapper;

    public FiscalYearFilter(IdentityFiscalYearContextResolver fiscalYearContextResolver) {
        this(fiscalYearContextResolver, null, null);
    }

    @Autowired
    public FiscalYearFilter(
            IdentityFiscalYearContextResolver fiscalYearContextResolver,
            @Qualifier("handlerExceptionResolver") ObjectProvider<HandlerExceptionResolver> resolverProvider,
            ObjectProvider<ObjectMapper> objectMapperProvider) {
        this.fiscalYearContextResolver = fiscalYearContextResolver;
        this.handlerExceptionResolver = resolverProvider != null ? resolverProvider.getIfAvailable() : null;
        this.objectMapper = objectMapperProvider != null ? objectMapperProvider.getIfAvailable() : new ObjectMapper();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            boolean bootstrapRead = isBootstrapReadRequest(request);
            String header = request.getHeader(HEADER_FISCAL_YEAR_ID);
            Long requestedFiscalYearId = null;

            if (header != null && !header.isBlank()) {
                requestedFiscalYearId = parseFiscalYearId(header);
                if (requestedFiscalYearId == null && !bootstrapRead) {
                    throw FiscalYearOperationException.invalidId(header);
                }
            }

            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated()
                    && !(auth instanceof AnonymousAuthenticationToken)
                    && auth.getPrincipal() instanceof AuthenticatedUser) {
                Long tenantId = resolveTenantId();
                Long companyId = BusinessContext.getCompanyId();
                if (tenantId != null && companyId != null) {
                    FiscalYearContext.FiscalYearSnapshot snapshot =
                            fiscalYearContextResolver.loadSnapshot(tenantId, companyId, requestedFiscalYearId);
                    if (bootstrapRead && requestedFiscalYearId != null && !snapshot.requestedOwned()) {
                        snapshot = fiscalYearContextResolver.loadSnapshot(tenantId, companyId, null);
                    }
                    FiscalYearContext.setSnapshot(snapshot);

                    if (requestedFiscalYearId != null
                            && !bootstrapRead
                            && !isFiscalYearLifecycleRequest(request)
                            && !snapshot.requestedOwned()) {
                        throw FiscalYearOperationException.unauthorizedAccess(
                                "Fiscal year " + requestedFiscalYearId + " does not belong to company " + companyId + ".");
                    }

                    if (!isReadRequest(request) && !isFiscalYearLifecycleRequest(request)) {
                        enforceUnlockedForWrite(snapshot);
                    }
                }
            }

            filterChain.doFilter(request, response);
        } catch (BaseApiException ex) {
            if (handlerExceptionResolver != null
                    && handlerExceptionResolver.resolveException(request, response, null, ex) != null) {
                return;
            }
            writeErrorResponse(request, response, ex);
        } finally {
            FiscalYearContext.clear();
        }
    }

    private void enforceUnlockedForWrite(FiscalYearContext.FiscalYearSnapshot snapshot) {
        if (!snapshot.companyHasFiscalYears()) {
            return;
        }
        if (snapshot.requestedOwned() && snapshot.requestedLocked()) {
            throw FiscalYearOperationException.locked(
                    "Cannot write into locked fiscal year ID " + snapshot.requestedFiscalYearId());
        }
        if (snapshot.activeFiscalYearId() != null && snapshot.activeLocked()) {
            throw FiscalYearOperationException.locked(
                    "Cannot write into locked active fiscal year: "
                            + snapshot.activeCode() + " (" + snapshot.activeName() + ")");
        }
    }

    private boolean isReadRequest(HttpServletRequest request) {
        String method = request.getMethod();
        return method != null && READ_METHODS.contains(method.toUpperCase());
    }

    private boolean isBootstrapReadRequest(HttpServletRequest request) {
        if (!isReadRequest(request)) {
            return false;
        }
        String path = resolveNormalizedPath(request);
        return path.equals("/api/v1/identity/companies")
                || path.startsWith("/api/v1/identity/companies/")
                || path.equals("/api/v1/identity/auth")
                || path.startsWith("/api/v1/identity/auth/")
                || path.equals("/api/v1/auth")
                || path.startsWith("/api/v1/auth/")
                || path.equals("/api/v1/identity/fiscal-years")
                || path.startsWith("/api/v1/identity/fiscal-years/")
                || path.equals("/api/v1/identity/master-fiscal-years")
                || path.startsWith("/api/v1/identity/master-fiscal-years/")
                || path.equals("/api/v1/identity/branches")
                || path.startsWith("/api/v1/identity/branches/")
                || path.equals("/api/v1/identity/users/me")
                || path.equals("/api/v1/identity/user-permissions/me")
                || path.equals("/api/v1/pos/menu")
                || path.equals("/api/v1/procurement/menu")
                || path.equals("/api/v1/sales/menu");
    }

    private boolean isFiscalYearLifecycleRequest(HttpServletRequest request) {
        String path = resolveNormalizedPath(request);
        return path.startsWith("/api/v1/identity/")
                || path.startsWith("/api/v1/auth/")
                || path.startsWith("/api/v1/finance/year-end-closing");
    }

    private String resolveNormalizedPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (uri != null && contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        if ((uri == null || uri.isBlank()) && request.getServletPath() != null) {
            uri = request.getServletPath();
        }
        return uri != null ? uri : "";
    }

    private Long resolveTenantId() {
        String raw = TenantContext.getTenantId();
        if (raw == null || raw.isBlank()) {
            raw = RequestContext.getTenantId();
        }
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Long parseFiscalYearId(String header) {
        try {
            long parsed = Long.parseLong(header.trim());
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private void writeErrorResponse(HttpServletRequest request, HttpServletResponse response, BaseApiException ex)
            throws IOException {
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(ex.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiError error = new ApiError(
                ex.getErrorCode(),
                ex.getMessage(),
                request.getRequestURI(),
                Instant.now(),
                null
        );
        ObjectMapper mapper = objectMapper != null ? objectMapper : new ObjectMapper();
        mapper.findAndRegisterModules();
        response.getWriter().write(mapper.writeValueAsString(error));
    }
}
