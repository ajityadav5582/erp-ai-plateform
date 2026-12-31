package com.erp.business.finance.application.pdc;

import com.erp.business.finance.application.pdc.PdcDtos.BouncePdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.CancelPdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.ClearPdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.CreatePdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.DepositPdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.PdcChequeResponse;
import com.erp.business.finance.application.pdc.PdcDtos.PdcPageResponse;
import com.erp.business.finance.application.pdc.PdcDtos.PdcSummaryResponse;
import com.erp.business.finance.domain.pdc.PdcDirection;
import com.erp.business.finance.domain.pdc.PdcSourceType;
import com.erp.business.finance.domain.pdc.PdcStatus;
import com.erp.platform.shared.event.PdcChequeBouncedEvent;
import com.erp.platform.shared.event.PdcChequeRecordedEvent;

import java.time.LocalDate;

public interface PdcService {

    PdcPageResponse listPdcs(
            Long tenantId,
            Long companyId,
            PdcDirection direction,
            PdcStatus status,
            String dueFilter,
            String search,
            Long branchId,
            boolean includeAllBranches,
            int page,
            int size
    );

    PdcSummaryResponse getSummary(
            Long tenantId,
            Long companyId,
            Long branchId,
            boolean includeAllBranches
    );

    PdcChequeResponse createStandalone(Long tenantId, Long companyId, CreatePdcRequest request, String actor);

    PdcChequeResponse depositPdc(Long tenantId, Long companyId, Long pdcId, DepositPdcRequest request, String actor);

    PdcChequeResponse clearPdc(Long tenantId, Long companyId, Long pdcId, ClearPdcRequest request, String actor);

    PdcChequeResponse bouncePdc(Long tenantId, Long companyId, Long pdcId, BouncePdcRequest request, String actor);

    PdcChequeResponse cancelPdc(Long tenantId, Long companyId, Long pdcId, CancelPdcRequest request, String actor);

    void recordFromOperationalEvent(PdcChequeRecordedEvent event);

    boolean clearFromSourceEventIfPresent(
            Long tenantId,
            Long companyId,
            PdcSourceType sourceType,
            Long sourceId,
            LocalDate clearDate,
            String bankAccountIdOrCode,
            String actor
    );

    void bounceFromSourceEvent(PdcChequeBouncedEvent event);
}
