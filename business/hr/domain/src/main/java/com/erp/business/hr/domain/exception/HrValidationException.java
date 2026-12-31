package com.erp.business.hr.domain.exception;

import com.erp.platform.common.exception.BaseApiException;
import org.springframework.http.HttpStatus;

public class HrValidationException extends BaseApiException {

    private static final long serialVersionUID = 1L;

    public HrValidationException(String message) {
        super(HttpStatus.BAD_REQUEST, "HR_VALIDATION_ERROR", message);
    }
}
