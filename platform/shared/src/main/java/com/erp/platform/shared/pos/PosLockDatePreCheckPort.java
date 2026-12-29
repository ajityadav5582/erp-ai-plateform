package com.erp.platform.shared.pos;

import java.time.LocalDate;

/**
 * Cross-module pre-check preventing {@code books_lock_date} /
 * {@code books_closed_up_to} from advancing while {@code PENDING} or
 * {@code FAILED} POS sales integration jobs exist on or before the target date.
 */
public interface PosLockDatePreCheckPort {

    long countBlockingJobsUpToDate(Long tenantId, Long companyId, LocalDate targetLockDate);
}
