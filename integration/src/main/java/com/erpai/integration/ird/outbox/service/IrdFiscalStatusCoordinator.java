package com.erpai.integration.ird.outbox.service;

import com.erp.business.pos.interfaces.fiscal.PosTransactionFiscalStatusPort;
import com.erp.business.sales.interfaces.fiscal.SalesInvoiceFiscalStatusPort;
import com.erpai.integration.ird.outbox.entity.IrdInvoiceType;
import com.erpai.integration.ird.outbox.entity.IrdSourceModule;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

/**
 * Dispatches IRD/CBMS sync status updates to the owning Sales and POS modules
 * via their public interface ports instead of executing cross-module native SQL.
 */
@Component
public class IrdFiscalStatusCoordinator {

    private final ObjectProvider<SalesInvoiceFiscalStatusPort> salesInvoiceFiscalStatusPort;
    private final ObjectProvider<PosTransactionFiscalStatusPort> posTransactionFiscalStatusPort;

    public IrdFiscalStatusCoordinator(
            ObjectProvider<SalesInvoiceFiscalStatusPort> salesInvoiceFiscalStatusPort,
            ObjectProvider<PosTransactionFiscalStatusPort> posTransactionFiscalStatusPort) {
        this.salesInvoiceFiscalStatusPort = salesInvoiceFiscalStatusPort;
        this.posTransactionFiscalStatusPort = posTransactionFiscalStatusPort;
    }

    /** Updates owning module records when an invoice push succeeds (HTTP 200 or already registered). */
    public void onSyncSucceeded(IrdSourceModule sourceModule,
                              IrdInvoiceType invoiceType,
                              Long sourceTransactionId,
                              Instant syncTime) {
        if (invoiceType == IrdInvoiceType.CREDIT_NOTE || sourceTransactionId == null) {
            return;
        }
        IrdSourceModule resolvedModule = sourceModule != null ? sourceModule : IrdSourceModule.SALES;
        if (resolvedModule == IrdSourceModule.POS) {
            PosTransactionFiscalStatusPort posPort = posTransactionFiscalStatusPort.getIfAvailable();
            if (posPort != null) {
                posPort.markCbmsSynced(sourceTransactionId, syncTime);
            }
            return;
        }

        SalesInvoiceFiscalStatusPort salesPort = salesInvoiceFiscalStatusPort.getIfAvailable();
        if (salesPort != null) {
            Optional<Long> linkedPosTxId = salesPort.markCbmsSynced(sourceTransactionId, syncTime);
            linkedPosTxId.ifPresent(posTxId -> {
                PosTransactionFiscalStatusPort posPort = posTransactionFiscalStatusPort.getIfAvailable();
                if (posPort != null) {
                    posPort.markCbmsSynced(posTxId, syncTime);
                }
            });
        }
    }

    /** Updates owning module records when an invoice push fails so retry counters stay accurate. */
    public void onSyncFailed(IrdSourceModule sourceModule,
                             IrdInvoiceType invoiceType,
                             Long sourceTransactionId) {
        if (invoiceType == IrdInvoiceType.CREDIT_NOTE || sourceTransactionId == null) {
            return;
        }
        IrdSourceModule resolvedModule = sourceModule != null ? sourceModule : IrdSourceModule.SALES;
        if (resolvedModule == IrdSourceModule.POS) {
            PosTransactionFiscalStatusPort posPort = posTransactionFiscalStatusPort.getIfAvailable();
            if (posPort != null) {
                posPort.recordCbmsSyncFailure(sourceTransactionId);
            }
            return;
        }

        SalesInvoiceFiscalStatusPort salesPort = salesInvoiceFiscalStatusPort.getIfAvailable();
        if (salesPort != null) {
            Optional<Long> linkedPosTxId = salesPort.recordCbmsSyncFailure(sourceTransactionId);
            linkedPosTxId.ifPresent(posTxId -> {
                PosTransactionFiscalStatusPort posPort = posTransactionFiscalStatusPort.getIfAvailable();
                if (posPort != null) {
                    posPort.recordCbmsSyncFailure(posTxId);
                }
            });
        }
    }
}
