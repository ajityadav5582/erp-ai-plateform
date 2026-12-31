package com.erp.business.hr.domain.exception;

import com.erp.platform.common.exception.BaseApiException;
import org.springframework.http.HttpStatus;

public class HrResourceNotFoundException extends BaseApiException {

    private static final long serialVersionUID = 1L;

    public HrResourceNotFoundException(String resourceName, Object identifier) {
        super(HttpStatus.NOT_FOUND, "HR_NOT_FOUND", resourceName + " not found: " + identifier);
    }

    public HrResourceNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "HR_NOT_FOUND", message);
    }
}
