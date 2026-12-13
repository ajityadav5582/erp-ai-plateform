package com.erp.platform.identity.domain.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when removing a user-branch assignment would leave the user without any
 * branch assignment, which would make the user unable to operate within the company.
 *
 * <p>Maps to HTTP 409 Conflict via {@link com.erp.platform.common.exception.BaseApiException}.
 *
 * @since 1.0.0
 */
public class CannotRemoveLastBranchException extends UserBranchOperationException {

    private static final long serialVersionUID = 1L;

    public CannotRemoveLastBranchException(String message) {
        super(HttpStatus.CONFLICT, "CANNOT_REMOVE_LAST_BRANCH", message, null);
    }
}