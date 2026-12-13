package com.erp.business.sales.interfaces.adapter;

import com.erp.business.sales.interfaces.fiscal.SalesInvoiceFiscalStatusPort;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * Adapter implementing {@link SalesInvoiceFiscalStatusPort} via {@link SalesInvoiceRepository}.
 */
@Service
@RequiredArgsConstructor
public class SalesInvoiceFiscalStatusAdapter implements SalesInvoiceFiscalStatusPort {

    private final SalesInvoiceRepository salesInvoiceRepository;

    @Override
    @Transactional
    public Optional<Long> markCbmsSynced(Long salesInvoiceId, Instant syncTime) {
        if (salesInvoiceId == null) {
            return Optional.empty();
        }
        return salesInvoiceRepository.findById(salesInvoiceId).map(invoice -> {
            invoice.markCbmsSynced(syncTime, null);
            salesInvoiceRepository.save(invoice);
            return invoice.getPosTransactionId();
        });
    }

    @Override
    @Transactional
    public Optional<Long> recordCbmsSyncFailure(Long salesInvoiceId) {
        if (salesInvoiceId == null) {
            return Optional.empty();
        }
        return salesInvoiceRepository.findById(salesInvoiceId).map(invoice -> {
            invoice.recordCbmsSyncFailure(null);
            salesInvoiceRepository.save(invoice);
            return invoice.getPosTransactionId();
        });
    }
}
