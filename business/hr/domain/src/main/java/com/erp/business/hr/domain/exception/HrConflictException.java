package com.erp.business.hr.domain.exception;

import com.erp.platform.common.exception.BaseApiException;
import org.springframework.http.HttpStatus;

public class HrConflictException extends BaseApiException {

    private static final long serialVersionUID = 1L;

    public HrConflictException(String message) {
        super(HttpStatus.CONFLICT, "HR_CONFLICT", message);
    }
}
