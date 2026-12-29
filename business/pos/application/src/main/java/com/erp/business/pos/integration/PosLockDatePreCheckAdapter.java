package com.erp.business.pos.integration;

import com.erp.platform.shared.pos.PosLockDatePreCheckPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Component
@RequiredArgsConstructor
public class PosLockDatePreCheckAdapter implements PosLockDatePreCheckPort {

    private final PosSalesIntegrationJobRepository jobRepository;

    @Override
    @Transactional(readOnly = true)
    public long countBlockingJobsUpToDate(Long tenantId, Long companyId, LocalDate targetLockDate) {
        if (tenantId == null || companyId == null || targetLockDate == null) {
            return 0L;
        }
        return jobRepository.countBlockingJobsUpToDate(tenantId, companyId, targetLockDate);
    }
}
