package com.erp.platform.identity.domain.exception;

import com.erp.platform.common.exception.BaseApiException;
import org.springframework.http.HttpStatus;

/**
 * Exception thrown when a province cannot be located.
 *
 * @since 1.0.0
 */
public class ProvinceNotFoundException extends BaseApiException {

    private static final long serialVersionUID = 1L;

    /**
     * Constructs a new province not found exception.
     *
     * @param message the detail message
     */
    public ProvinceNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "PROVINCE_NOT_FOUND", message);
    }
}
