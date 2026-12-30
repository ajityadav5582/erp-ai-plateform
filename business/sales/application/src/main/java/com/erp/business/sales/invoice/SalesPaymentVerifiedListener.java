package com.erp.business.sales.invoice;

import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.platform.shared.payment.PaymentSourceType;
import com.erp.platform.shared.payment.PaymentVerifiedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;

/**
 * Marks a {@link SalesInvoice} as paid/partially paid when a centralized payment gateway
 * confirms settlement for {@link PaymentSourceType#SALES_INVOICE}.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class SalesPaymentVerifiedListener {

    private final SalesInvoiceRepository salesInvoiceRepository;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPaymentVerified(PaymentVerifiedEvent event) {
        if (event == null
                || event.sourceType() != PaymentSourceType.SALES_INVOICE
                || event.sourceId() == null
                || event.amount() == null
                || event.amount().signum() <= 0) {
            return;
        }
        salesInvoiceRepository.findByTenantIdAndCompanyIdAndId(
                event.tenantId(), event.companyId(), event.sourceId())
                .ifPresent(invoice -> applyPaymentIfDue(invoice, event));
    }

    private void applyPaymentIfDue(SalesInvoice invoice, PaymentVerifiedEvent event) {
        BigDecimal balance = invoice.getBalanceAmount();
        if (balance == null || balance.signum() <= 0) {
            return;
        }
        BigDecimal applyAmt = event.amount().min(balance);
        if (applyAmt.signum() > 0) {
            invoice.recordPayment(applyAmt);
            salesInvoiceRepository.save(invoice);
            log.info("Marked SalesInvoice {} settled by {} ({}) for amount {}",
                    invoice.getInvoiceNumber(), event.provider(), event.internalRef(), applyAmt);
        }
    }
}
