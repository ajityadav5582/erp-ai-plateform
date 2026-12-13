package com.erp.platform.identity.domain.exception;

import com.erp.platform.common.exception.BaseApiException;
import org.springframework.http.HttpStatus;

/**
 * Exception thrown when a user department assignment is not found.
 *
 * @since 1.0.0
 */
public class UserDepartmentNotFoundException extends BaseApiException {

    private static final long serialVersionUID = 1L;

    public UserDepartmentNotFoundException(Long userDepartmentId) {
        super(HttpStatus.NOT_FOUND, "USER_DEPARTMENT_NOT_FOUND",
                "User department assignment not found with ID: " + userDepartmentId);
    }

    public UserDepartmentNotFoundException(Long userId, Long departmentId) {
        super(HttpStatus.NOT_FOUND, "USER_DEPARTMENT_NOT_FOUND",
                "User department assignment not found for user ID: " + userId + " and department ID: " + departmentId);
    }

    public UserDepartmentNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "USER_DEPARTMENT_NOT_FOUND", message);
    }
}
