package com.erp.platform.common.exception;

import org.springframework.http.HttpStatus;

import java.io.Serial;

/**
 * Exception thrown when fiscal year selection, scoping, or lock validation fails.
 *
 * <p>Extends {@link BaseApiException} so Spring MVC's shared
 * {@code GlobalExceptionHandler} and servlet filters render structured {@link ApiError}
 * responses with the appropriate HTTP status (400 / 403 / 409).
 */
public class FiscalYearOperationException extends BaseApiException {

    @Serial
    private static final long serialVersionUID = 1L;

    public FiscalYearOperationException(HttpStatus status, String errorCode, String message) {
        super(status, errorCode, message);
    }

    public static FiscalYearOperationException invalidId(String header) {
        return new FiscalYearOperationException(
                HttpStatus.BAD_REQUEST,
                "FISCAL_YEAR_ID_INVALID",
                "Fiscal year id must be a positive number: " + header
        );
    }

    public static FiscalYearOperationException missingContext() {
        return new FiscalYearOperationException(
                HttpStatus.BAD_REQUEST,
                "FISCAL_YEAR_CONTEXT_MISSING",
                "Active fiscal year context is required. Select an active fiscal year for the company or send X-Fiscal-Year-Id."
        );
    }

    public static FiscalYearOperationException locked(String detail) {
        return new FiscalYearOperationException(
                HttpStatus.CONFLICT,
                "FISCAL_YEAR_LOCKED",
                detail
        );
    }

    public static FiscalYearOperationException unauthorizedAccess(String detail) {
        return new FiscalYearOperationException(
                HttpStatus.FORBIDDEN,
                "FISCAL_YEAR_ACCESS_DENIED",
                detail
        );
    }

    public static FiscalYearOperationException outOfRange(String detail) {
        return new FiscalYearOperationException(
                HttpStatus.BAD_REQUEST,
                "FISCAL_YEAR_OUT_OF_RANGE",
                detail
        );
    }
}
