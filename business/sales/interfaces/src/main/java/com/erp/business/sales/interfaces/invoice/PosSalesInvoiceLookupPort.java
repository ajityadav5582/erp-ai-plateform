package com.erp.business.sales.interfaces.invoice;

import java.util.Optional;

/**
 * Cross-module lookup allowing POS void validation to check whether a fiscal
 * SalesInvoice has already been materialized for a POS transaction.
 */
public interface PosSalesInvoiceLookupPort {

    record LinkedInvoiceSummary(
            Long invoiceId,
            String invoiceNumber,
            String status
    ) {}

    Optional<LinkedInvoiceSummary> findActiveByPosTransactionId(
            Long tenantId,
            Long companyId,
            Long posTransactionId
    );
}
