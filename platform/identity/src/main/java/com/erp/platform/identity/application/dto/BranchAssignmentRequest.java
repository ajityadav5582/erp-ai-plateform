package com.erp.platform.identity.application.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Request DTO for a single branch assignment during user create/update.
 *
 * @param branchId the branch to assign
 * @param isPrimary whether this branch is the primary branch for the user
 */
public record BranchAssignmentRequest(
        @NotNull(message = "Branch ID is required")
        Long branchId,

        Boolean isPrimary
) {
}
