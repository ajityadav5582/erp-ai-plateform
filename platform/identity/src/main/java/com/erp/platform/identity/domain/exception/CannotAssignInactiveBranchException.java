package com.erp.platform.identity.domain.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a user-branch assignment to an INACTIVE branch is attempted.
 *
 * <p>INACTIVE branches must not be used for new assignments (including primary
 * designation). Existing assignments are preserved for audit. Maps to HTTP 409
 * Conflict via {@link com.erp.platform.common.exception.BaseApiException}.
 *
 * @since 1.0.0
 */
public class CannotAssignInactiveBranchException extends UserBranchOperationException {

    private static final long serialVersionUID = 1L;

    public CannotAssignInactiveBranchException(String message) {
        super(HttpStatus.CONFLICT, "CANNOT_ASSIGN_INACTIVE_BRANCH", message, null);
    }
}