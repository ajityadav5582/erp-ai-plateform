package com.erp.business.finance.asset;

import com.erp.business.finance.asset.dto.*;
import com.erp.business.finance.domain.DepreciationPool;

import java.util.List;

public interface FixedAssetService {
    FixedAssetResponse createAsset(Long tenantId, Long companyId, CreateFixedAssetRequest request);
    FixedAssetResponse getAssetById(Long tenantId, Long companyId, Long id);
    List<FixedAssetResponse> listAssets(Long tenantId, Long companyId, DepreciationPool pool);
    FixedAssetResponse updateAsset(Long tenantId, Long companyId, Long id, UpdateFixedAssetRequest request);
    FixedAssetResponse disposeAsset(Long tenantId, Long companyId, Long id, DisposeFixedAssetRequest request);
    List<DepreciationScheduleResponse> calculateDepreciationSchedule(Long tenantId, Long companyId, String fiscalYearCode);

    List<DepreciationScheduleResponse> calculateDepreciationSchedule(Long tenantId, Long companyId, String fiscalYearCode, Long branchId);
    DepreciationRunResponse postDepreciationVoucher(Long tenantId, Long companyId, String fiscalYearCode, Long branchId);
    List<DepreciationRunItemResponse> listDepreciationRuns(Long tenantId, Long companyId);
    DepreciationRunItemResponse undoDepreciationRun(Long tenantId, Long companyId, Long runId);
    Annex5ScheduleResponse calculateAnnex5Schedule(Long tenantId, Long companyId, Long fiscalYearId, Long branchId);
}
