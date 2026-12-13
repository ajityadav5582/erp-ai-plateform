package com.erp.platform.identity.domain.exception;

import com.erp.platform.common.exception.BaseApiException;
import org.springframework.http.HttpStatus;

/**
 * Exception thrown when a department cannot be found.
 *
 * <p>Maps to HTTP 404 Not Found in the global exception handler.
 *
 * @since 1.0.0
 */
public class DepartmentNotFoundException extends BaseApiException {

    private static final long serialVersionUID = 1L;

    public DepartmentNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "DEPARTMENT_NOT_FOUND", message);
    }

    public DepartmentNotFoundException(String message, Throwable cause) {
        super(HttpStatus.NOT_FOUND, "DEPARTMENT_NOT_FOUND", message, cause);
    }
}
