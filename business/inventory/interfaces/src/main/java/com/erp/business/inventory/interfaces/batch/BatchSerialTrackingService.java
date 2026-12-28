package com.erp.business.inventory.interfaces.batch;

import java.math.BigDecimal;
import java.util.List;

/**
 * Cross-module port for opt-in batch/expiry (FEFO) and serial-number tracking.
 * Untracked items and {@code SERVICE} / {@code FINISHED_GOODS} items are a fast no-op.
 */
public interface BatchSerialTrackingService {

    void recordInbound(InboundBatchSerialRequest request);

    void reverseInbound(Long tenantId, Long companyId, Long branchId, Long itemId,
                        BigDecimal quantity, String batchNumber, List<String> serialNumbers);

    OutboundLotAllocation allocateOutbound(OutboundLotRequest request);

    void releaseOutboundForInvoice(Long tenantId, Long companyId, Long salesInvoiceId);
}
