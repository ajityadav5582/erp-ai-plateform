package com.erp.platform.identity.application.dto;

import jakarta.validation.constraints.Pattern;

/**
 * Admin-only request to update per-company digital stamp & signature assets,
 * sizing, and conditional document placement toggles.
 */
public record UpdateStampSignatureRequest(
        String stampImageUrl,
        String signatureImageUrl,
        Boolean clearStampImage,
        Boolean clearSignatureImage,
        @Pattern(regexp = "SMALL|MEDIUM|LARGE",
                message = "stampSignatureSize must be one of: SMALL, MEDIUM, LARGE")
        String stampSignatureSize,
        Boolean stampOnInvoices,
        Boolean stampOnReceipts,
        Boolean stampOnNotes
) {
}
