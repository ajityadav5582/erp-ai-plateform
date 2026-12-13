package com.erp.platform.identity.interfaces.rest;

import com.erp.platform.common.exception.ApiError;
import com.erp.platform.tenant.domain.exception.TenantOperationException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;

/**
 * Identity-specific exception handler for {@link TenantOperationException}.
 *
 * <p>Deliberately does <em>not</em> extend {@code AbstractGlobalExceptionHandler}
 * so it declares no catch-all {@code Exception.class} handler; common platform
 * and business exceptions are handled by {@code platformSharedGlobalExceptionHandler}
 * without competing advice precedence in the monolith.
 *
 * @since 1.0.0
 */
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@org.springframework.stereotype.Component("identityGlobalExceptionHandler")
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Tenant lifecycle / business-rule violation → 409 Conflict.
     *
     * @param ex      the tenant operation failure
     * @param request the current request
     * @return the standard error response
     */
    @ExceptionHandler(TenantOperationException.class)
    public ResponseEntity<ApiError> handleTenantOperation(TenantOperationException ex, HttpServletRequest request) {
        ApiError error = new ApiError(
                "TENANT_OPERATION_CONFLICT",
                ex.getMessage(),
                request.getRequestURI(),
                Instant.now());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
    }
}
