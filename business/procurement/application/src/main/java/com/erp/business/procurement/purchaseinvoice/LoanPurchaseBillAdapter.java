package com.erp.business.procurement.purchaseinvoice;

import com.erp.business.procurement.purchaseinvoice.domain.PurchaseInvoice;
import com.erp.business.procurement.purchaseinvoice.infrastructure.persistence.PurchaseInvoiceRepository;
import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.shared.finance.LoanPurchaseBillPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Component
@RequiredArgsConstructor
public class LoanPurchaseBillAdapter implements LoanPurchaseBillPort {

    private final PurchaseInvoiceRepository invoiceRepository;

    @Override
    @Transactional
    public void settlePurchaseBillByLoan(Long tenantId, Long companyId, Long purchaseBillId,
                                         BigDecimal financedAmount, String loanNumber) {
        if (purchaseBillId == null || financedAmount == null || financedAmount.signum() <= 0) {
            return;
        }
        PurchaseInvoice invoice = invoiceRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, purchaseBillId)
                .orElseThrow(() -> new ResourceNotFoundException("Linked purchase bill not found: " + purchaseBillId));
        try {
            invoice.recordPayment(financedAmount);
            invoiceRepository.save(invoice);
        } catch (IllegalStateException ex) {
            throw new ConflictException(
                    "Cannot settle purchase bill " + invoice.getInvoiceNumber()
                            + " via loan " + loanNumber + ": " + ex.getMessage());
        }
    }
}
