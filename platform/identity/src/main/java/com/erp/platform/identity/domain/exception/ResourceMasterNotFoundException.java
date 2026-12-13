package com.erp.platform.identity.domain.exception;

import com.erp.platform.common.exception.BaseApiException;
import org.springframework.http.HttpStatus;

/**
 * Exception thrown when a resource cannot be located.
 *
 * @since 1.0.0
 */
public class ResourceMasterNotFoundException extends BaseApiException {

    private static final long serialVersionUID = 1L;

    /**
     * Constructs a new resource not found exception.
     *
     * @param message the detail message
     */
    public ResourceMasterNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", message);
    }
}
