package com.erp.business.sales.receipt;

import com.erp.business.sales.invoice.SalesInvoiceService;
import com.erp.business.sales.receipt.domain.CustomerReceipt;
import com.erp.business.sales.receipt.domain.CustomerReceiptAllocation;
import com.erp.business.sales.receipt.domain.ReceiptStatus;
import com.erp.business.sales.receipt.infrastructure.persistence.CustomerReceiptRepository;
import com.erp.platform.shared.event.PdcStatusSyncEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Synchronizes CustomerReceipt status and invoice allocations when a PDC is deposited/cleared/bounced
 * from the centralized Finance PDC Register (/finance/pdc).
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class CustomerPdcSyncListener {

    private final CustomerReceiptRepository receiptRepository;
    private final SalesInvoiceService salesInvoiceService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPdcStatusSync(PdcStatusSyncEvent event) {
        if (event == null || !"CUSTOMER_RECEIPT".equals(event.sourceType()) || event.sourceId() == null) {
            return;
        }
        receiptRepository.findByTenantIdAndCompanyIdAndIdForUpdate(
                event.tenantId(), event.companyId(), event.sourceId()
        ).ifPresent(receipt -> {
            String actor = event.actor() != null ? event.actor() : "pdc-sync";
            switch (event.targetStatus()) {
                case "DEPOSITED" -> {
                    if (receipt.getStatus() == ReceiptStatus.PENDING_CLEARANCE) {
                        receipt.markDeposited();
                        receiptRepository.save(receipt);
                    }
                }
                case "CLEARED" -> {
                    if (receipt.getStatus() == ReceiptStatus.PENDING_CLEARANCE
                            || receipt.getStatus() == ReceiptStatus.DEPOSITED) {
                        receipt.clearCheque(actor);
                        for (CustomerReceiptAllocation alloc : receipt.getAllocations()) {
                            salesInvoiceService.recordPayment(
                                    event.tenantId(), event.companyId(),
                                    alloc.getSalesInvoiceId(), alloc.getAllocatedAmount());
                        }
                        receiptRepository.save(receipt);
                    }
                }
                case "BOUNCED" -> {
                    if (receipt.getStatus() == ReceiptStatus.PENDING_CLEARANCE
                            || receipt.getStatus() == ReceiptStatus.DEPOSITED) {
                        receipt.bounceCheque(event.reason() != null ? event.reason() : "PDC bounced");
                        receiptRepository.save(receipt);
                    }
                }
                case "CANCELLED" -> {
                    if (receipt.getStatus() == ReceiptStatus.PENDING_CLEARANCE
                            || receipt.getStatus() == ReceiptStatus.DEPOSITED) {
                        receipt.cancel(actor, event.reason() != null ? event.reason() : "PDC cancelled");
                        receiptRepository.save(receipt);
                    }
                }
                default -> log.debug("Ignoring unknown PdcStatusSyncEvent status {}", event.targetStatus());
            }
        });
    }
}
