package com.erp.business.sales.receipt.mapper;

import com.erp.business.sales.receipt.domain.CustomerReceipt;
import com.erp.business.sales.receipt.dto.CustomerReceiptResponse;
import com.erp.business.sales.receipt.dto.ReceiptAllocationResponse;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/**
 * Maps the {@link CustomerReceipt} aggregate to its read model.
 */
@Component
public class CustomerReceiptMapper {

    public CustomerReceiptResponse toResponse(CustomerReceipt receipt) {
        List<ReceiptAllocationResponse> allocations = receipt.getAllocations() == null
                ? Collections.emptyList()
                : receipt.getAllocations().stream()
                .map(a -> new ReceiptAllocationResponse(
                        a.getId(),
                        a.getSalesInvoiceId(),
                        a.getInvoiceNumber(),
                        a.getAllocatedAmount(),
                        a.getDiscountAmount(),
                        a.getNotes()
                ))
                .toList();

        return new CustomerReceiptResponse(
                receipt.getId(),
                receipt.getTenantId(),
                receipt.getCompanyId(),
                receipt.getReceiptNumber(),
                receipt.getFiscalYearId(),
                receipt.getBranchId(),
                receipt.getInvoiceId(),
                receipt.getInvoiceNumber(),
                receipt.getCustomerId(),
                receipt.getCustomerCode(),
                receipt.getCustomerName(),
                receipt.getAmount(),
                receipt.getUnallocatedAmount(),
                allocations,
                receipt.getPaymentMethod(),
                receipt.getReceiptDate(),
                receipt.getReference(),
                receipt.getNotes(),
                receipt.getChequeDate(),
                receipt.getBounceReason(),
                receipt.getStatus(),
                receipt.getVersion()
        );
    }
}
