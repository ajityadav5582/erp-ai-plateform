package com.erp.business.inventory.transfer;

import com.erp.business.inventory.domain.StockTransferStatus;
import com.erp.business.inventory.transfer.dto.CreateStockTransferRequest;
import com.erp.business.inventory.transfer.dto.StockTransferResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface StockTransferService {

    StockTransferResponse createTransfer(Long tenantId, Long companyId, CreateStockTransferRequest request);

    StockTransferResponse dispatchTransfer(Long tenantId, Long companyId, Long id);

    StockTransferResponse receiveTransfer(Long tenantId, Long companyId, Long id);

    StockTransferResponse cancelTransfer(Long tenantId, Long companyId, Long id, String reason);

    StockTransferResponse getTransferById(Long tenantId, Long companyId, Long id);

    Page<StockTransferResponse> listTransfers(Long tenantId, Long companyId,
                                              Long sourceWarehouseId, Long destinationWarehouseId,
                                              StockTransferStatus status, String term, Pageable pageable);

    default Page<StockTransferResponse> listTransfers(Long tenantId, Long companyId,
                                                      Long sourceWarehouseId, Long destinationWarehouseId,
                                                      StockTransferStatus status, String term,
                                                      boolean includeAllBranches, Pageable pageable) {
        return listTransfers(tenantId, companyId, sourceWarehouseId, destinationWarehouseId, status, term, pageable);
    }
}

