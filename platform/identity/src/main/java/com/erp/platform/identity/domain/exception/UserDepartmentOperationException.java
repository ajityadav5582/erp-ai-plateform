package com.erp.platform.identity.domain.exception;

import com.erp.platform.common.exception.BaseApiException;
import org.springframework.http.HttpStatus;

/**
 * Exception thrown when a user department operation violates business rules.
 *
 * @since 1.0.0
 */
public class UserDepartmentOperationException extends BaseApiException {

    private static final long serialVersionUID = 1L;

    public UserDepartmentOperationException(String message) {
        super(HttpStatus.CONFLICT, "USER_DEPARTMENT_OPERATION_CONFLICT", message);
    }
}
