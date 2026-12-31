package com.erp.business.procurement.supplierpayment;

import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceRepository;
import com.erp.business.procurement.supplierpayment.domain.SupplierPayment;
import com.erp.business.procurement.supplierpayment.domain.SupplierPaymentAllocation;
import com.erp.business.procurement.supplierpayment.domain.SupplierPaymentStatus;
import com.erp.business.procurement.supplierpayment.infrastructure.persistence.SupplierPaymentRepository;
import com.erp.platform.shared.event.PdcStatusSyncEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Comparator;
import java.util.List;

/**
 * Synchronizes SupplierPayment status and invoice balances when an issued PDC is
 * deposited/cleared/bounced/cancelled from the Finance PDC Register (/finance/pdc).
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class SupplierPdcSyncListener {

    private final SupplierPaymentRepository paymentRepository;
    private final PurchaseInvoiceRepository invoiceRepository;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPdcStatusSync(PdcStatusSyncEvent event) {
        if (event == null || !"SUPPLIER_PAYMENT".equals(event.sourceType()) || event.sourceId() == null) {
            return;
        }
        paymentRepository.findByIdForUpdate(
                event.tenantId(), event.companyId(), event.sourceId()
        ).ifPresent(payment -> {
            String actor = event.actor() != null ? event.actor() : "pdc-sync";
            switch (event.targetStatus()) {
                case "DEPOSITED" -> {
                    if (payment.getStatus() == SupplierPaymentStatus.PENDING_CLEARANCE) {
                        payment.markDeposited();
                        paymentRepository.save(payment);
                    }
                }
                case "CLEARED" -> {
                    if (payment.getStatus() == SupplierPaymentStatus.PENDING_CLEARANCE
                            || payment.getStatus() == SupplierPaymentStatus.DEPOSITED) {
                        payment.clearCheque(actor);
                        paymentRepository.save(payment);
                    }
                }
                case "BOUNCED" -> {
                    if (payment.getStatus() == SupplierPaymentStatus.PENDING_CLEARANCE
                            || payment.getStatus() == SupplierPaymentStatus.DEPOSITED) {
                        restoreInvoices(event.tenantId(), event.companyId(), payment);
                        payment.bounceCheque(event.reason() != null ? event.reason() : "PDC bounced");
                        paymentRepository.save(payment);
                    }
                }
                case "CANCELLED" -> {
                    if (payment.getStatus() == SupplierPaymentStatus.PENDING_CLEARANCE
                            || payment.getStatus() == SupplierPaymentStatus.DEPOSITED) {
                        restoreInvoices(event.tenantId(), event.companyId(), payment);
                        payment.cancel(actor, event.reason() != null ? event.reason() : "PDC cancelled");
                        paymentRepository.save(payment);
                    }
                }
                default -> log.debug("Ignoring unknown PdcStatusSyncEvent status {}", event.targetStatus());
            }
        });
    }

    private void restoreInvoices(Long tenantId, Long companyId, SupplierPayment payment) {
        List<SupplierPaymentAllocation> allocations = payment.getAllocations() != null
                ? payment.getAllocations() : List.of();
        if (allocations.isEmpty() && payment.getPurchaseInvoiceId() != null) {
            invoiceRepository.findByIdForUpdate(tenantId, companyId, payment.getPurchaseInvoiceId())
                    .ifPresent(inv -> {
                        inv.reversePayment(payment.getAmount());
                        invoiceRepository.saveAndFlush(inv);
                    });
        } else {
            for (SupplierPaymentAllocation alloc : allocations.stream()
                    .sorted(Comparator.comparing(SupplierPaymentAllocation::getPurchaseInvoiceId))
                    .toList()) {
                invoiceRepository.findByIdForUpdate(tenantId, companyId, alloc.getPurchaseInvoiceId())
                        .ifPresent(inv -> {
                            inv.reversePayment(alloc.getAllocatedAmount());
                            invoiceRepository.saveAndFlush(inv);
                        });
            }
        }
    }
}
