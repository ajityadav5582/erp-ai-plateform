package com.erp.platform.identity.interfaces.rest.filter;

import com.erp.platform.common.exception.ApiError;
import com.erp.platform.common.exception.BaseApiException;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchAccessEvaluator;
import com.erp.platform.identity.domain.exception.BranchOperationException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.security.authentication.AuthenticatedUser;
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
import org.springframework.http.HttpStatus;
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
 * Branch scoping filter.
 *
 * <p>Reads the {@code X-Branch-Id} header and resolves it into the
 * branch-scoped {@link BranchContext} thread-local after Spring Security
 * authentication has populated tenant, company, and user identity.
 *
 * <p>When the header is present it is validated against the user's branch
 * assignments within the (tenantId, companyId) scope. An unauthorized branch
 * yields {@code 403 BRANCH_ACCESS_DENIED}; a malformed value yields
 * {@code 400 BRANCH_ID_INVALID}.
 *
 * <p>Exceptions thrown during header validation are delegated to Spring MVC's
 * {@link HandlerExceptionResolver} (with a structured {@link ApiError} JSON
 * fallback) so servlet filter failures never turn into 500 errors.
 *
 * @since 1.0.0
 */
@Slf4j
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 10)
public class BranchFilter extends OncePerRequestFilter {

    /** Header carrying the selected branch id. */
    public static final String HEADER_BRANCH_ID = "X-Branch-Id";

    private final BranchAccessEvaluator branchAccessEvaluator;
    private final HandlerExceptionResolver handlerExceptionResolver;
    private final ObjectMapper objectMapper;

    public BranchFilter(BranchAccessEvaluator branchAccessEvaluator) {
        this(branchAccessEvaluator, null, null);
    }

    @Autowired
    public BranchFilter(
            BranchAccessEvaluator branchAccessEvaluator,
            @Qualifier("handlerExceptionResolver") ObjectProvider<HandlerExceptionResolver> resolverProvider,
            ObjectProvider<ObjectMapper> objectMapperProvider) {
        this.branchAccessEvaluator = branchAccessEvaluator;
        this.handlerExceptionResolver = resolverProvider != null ? resolverProvider.getIfAvailable() : null;
        this.objectMapper = objectMapperProvider != null ? objectMapperProvider.getIfAvailable() : new ObjectMapper();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            boolean bootstrapRead = isBootstrapReadRequest(request);
            String header = request.getHeader(HEADER_BRANCH_ID);
            Long validatedBranchId = null;

            if (header != null && !header.isBlank()) {
                Long branchId = parseBranchId(header);
                if (branchId == null) {
                    if (!bootstrapRead) {
                        throw new BranchOperationException(HttpStatus.BAD_REQUEST, "BRANCH_ID_INVALID",
                                "Branch id must be a positive number", null);
                    }
                } else {
                    try {
                        branchAccessEvaluator.verifyAccess(request, branchId);
                        validatedBranchId = branchId;
                    } catch (UnauthorizedBranchAccessException ex) {
                        if (!bootstrapRead) {
                            throw ex;
                        }
                        log.debug("Ignoring stale/unowned X-Branch-Id={} on bootstrap endpoint {}: {}",
                                branchId, resolveNormalizedPath(request), ex.getMessage());
                    }
                }
            }

            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated()
                    && !(auth instanceof AnonymousAuthenticationToken)
                    && auth.getPrincipal() instanceof AuthenticatedUser) {
                boolean allBranchesAllowed = branchAccessEvaluator.hasAllBranchAccess();
                Set<Long> allowedIds = validatedBranchId != null
                        ? Set.of(validatedBranchId)
                        : (allBranchesAllowed ? Set.of() : branchAccessEvaluator.resolveAllowedBranchIds());
                BranchContext.setScope(new BranchContext.BranchScope(validatedBranchId, allowedIds, allBranchesAllowed));
            } else if (validatedBranchId != null) {
                BranchContext.setBranchId(validatedBranchId);
            }

            filterChain.doFilter(request, response);
        } catch (BaseApiException ex) {
            if (handlerExceptionResolver != null
                    && handlerExceptionResolver.resolveException(request, response, null, ex) != null) {
                return;
            }
            writeErrorResponse(request, response, ex);
        } finally {
            BranchContext.clear();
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

    private boolean isBootstrapReadRequest(HttpServletRequest request) {
        String method = request.getMethod();
        if (method == null || !(method.equalsIgnoreCase("GET") || method.equalsIgnoreCase("HEAD") || method.equalsIgnoreCase("OPTIONS"))) {
            return false;
        }
        String path = resolveNormalizedPath(request);
        return path.equals("/api/v1/identity/companies")
                || path.startsWith("/api/v1/identity/companies/")
                || path.equals("/api/v1/identity/auth")
                || path.startsWith("/api/v1/identity/auth/")
                || path.equals("/api/v1/auth")
                || path.startsWith("/api/v1/auth/")
                || path.equals("/api/v1/identity/branches/my")
                || path.equals("/api/v1/identity/users/me")
                || path.equals("/api/v1/identity/user-permissions/me")
                || path.equals("/api/v1/identity/permissions/me")
                || path.equals("/api/v1/pos/menu")
                || path.equals("/api/v1/procurement/menu")
                || path.equals("/api/v1/sales/menu");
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

    private Long parseBranchId(String header) {
        try {
            long parsed = Long.parseLong(header.trim());
            if (parsed <= 0) {
                return null;
            }
            return parsed;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}