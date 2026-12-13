package com.erp.business.pos.register.exception;

import com.erp.platform.common.exception.BaseApiException;
import org.springframework.http.HttpStatus;

/**
 * Thrown when a POS register operation violates branch, warehouse, or shift-lifecycle invariants.
 */
public class PosRegisterOperationException extends BaseApiException {

    private static final long serialVersionUID = 1L;

    public PosRegisterOperationException(HttpStatus status, String errorCode, String message) {
        super(status, errorCode, message);
    }

    public PosRegisterOperationException(String message) {
        super(HttpStatus.CONFLICT, "POS_REGISTER_OPERATION_NOT_ALLOWED", message);
    }
}
