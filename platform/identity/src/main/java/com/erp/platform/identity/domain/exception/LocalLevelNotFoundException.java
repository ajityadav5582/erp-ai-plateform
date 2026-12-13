package com.erp.platform.identity.domain.exception;

import com.erp.platform.common.exception.BaseApiException;
import org.springframework.http.HttpStatus;

/**
 * Exception thrown when a local level cannot be located.
 *
 * @since 2.0.0
 */
public class LocalLevelNotFoundException extends BaseApiException {

    private static final long serialVersionUID = 1L;

    /**
     * Constructs a new local level not found exception.
     *
     * @param message the detail message
     */
    public LocalLevelNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "LOCAL_LEVEL_NOT_FOUND", message);
    }
}
