package com.erp.business.inventory.adjustment;

import com.erp.business.inventory.adjustment.dto.CreateStockAdjustmentRequest;
import com.erp.business.inventory.adjustment.dto.StockAdjustmentResponse;
import com.erp.business.inventory.domain.StockAdjustmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface StockAdjustmentService {

    StockAdjustmentResponse createAdjustment(Long tenantId, Long companyId, CreateStockAdjustmentRequest request);

    StockAdjustmentResponse getAdjustmentById(Long tenantId, Long companyId, Long id);

    StockAdjustmentResponse getAdjustmentByNumber(Long tenantId, Long companyId, String adjustmentNumber);

    Page<StockAdjustmentResponse> listAdjustments(Long tenantId, Long companyId, Pageable pageable);

    Page<StockAdjustmentResponse> listAdjustmentsByWarehouse(Long tenantId, Long companyId, Long warehouseId, Pageable pageable);

    Page<StockAdjustmentResponse> listAdjustmentsByStatus(Long tenantId, Long companyId, StockAdjustmentStatus status, Pageable pageable);

    Page<StockAdjustmentResponse> searchAdjustments(Long tenantId, Long companyId, String term, Pageable pageable);

    StockAdjustmentResponse postAdjustment(Long tenantId, Long companyId, Long id);

    StockAdjustmentResponse cancelAdjustment(Long tenantId, Long companyId, Long id);
}

