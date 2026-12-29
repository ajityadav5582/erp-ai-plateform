package com.erp.business.sales.invoice;

import com.erp.business.sales.interfaces.invoice.PosSalesInvoiceLookupPort;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PosSalesInvoiceLookupAdapter implements PosSalesInvoiceLookupPort {

    private final SalesInvoiceRepository salesInvoiceRepository;

    @Override
    @Transactional(readOnly = true)
    public Optional<LinkedInvoiceSummary> findActiveByPosTransactionId(
            Long tenantId,
            Long companyId,
            Long posTransactionId) {
        if (tenantId == null || companyId == null || posTransactionId == null) {
            return Optional.empty();
        }
        return salesInvoiceRepository
                .findByTenantIdAndCompanyIdAndPosTransactionId(tenantId, companyId, posTransactionId)
                .filter(inv -> inv.getStatus() != SalesInvoiceStatus.CANCELLED)
                .map(inv -> new LinkedInvoiceSummary(
                        inv.getId(),
                        inv.getInvoiceNumber(),
                        inv.getStatus().name()
                ));
    }
}
