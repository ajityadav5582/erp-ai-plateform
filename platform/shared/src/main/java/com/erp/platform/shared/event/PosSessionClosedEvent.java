package com.erp.platform.shared.event;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Domain event published when a POS cash register session is closed.
 * Carries the closing cash count and calculated variance (closingCashCounted - expectedCash).
 * Listened to by Finance module to post cash shortage or cash overage general ledger vouchers.
 */
public record PosSessionClosedEvent(
        Long tenantId,
        Long companyId,
        Long branchId,
        Long sessionId,
        String zReportNumber,
        BigDecimal openingCash,
        BigDecimal closingCash,
        BigDecimal expectedCash,
        BigDecimal variance,
        Instant closedAt
) {
    /**
     * Backwards-compatible constructor for callers without branchId.
     */
    public PosSessionClosedEvent(
            Long tenantId,
            Long companyId,
            Long sessionId,
            String zReportNumber,
            BigDecimal openingCash,
            BigDecimal closingCash,
            BigDecimal expectedCash,
            BigDecimal variance,
            Instant closedAt
    ) {
        this(tenantId, companyId, null, sessionId, zReportNumber, openingCash, closingCash, expectedCash, variance, closedAt);
    }
}
