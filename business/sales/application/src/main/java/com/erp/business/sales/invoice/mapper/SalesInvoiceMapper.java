package com.erp.business.sales.invoice.mapper;

import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceLine;
import com.erp.business.sales.invoice.domain.SalesInvoiceType;
import com.erp.business.sales.invoice.dto.SalesInvoiceLineResponse;
import com.erp.business.sales.invoice.dto.SalesInvoiceResponse;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Maps the {@link SalesInvoice} aggregate to its read model.
 */
@Component
public class SalesInvoiceMapper {

    public SalesInvoiceResponse toResponse(SalesInvoice invoice) {
        SalesInvoiceType type = invoice.getInvoiceType() != null ? invoice.getInvoiceType() : SalesInvoiceType.TAX_INVOICE;
        boolean hasBuyerPan = invoice.getCustomerPanNumber() != null && !invoice.getCustomerPanNumber().isBlank();
        String defaultFormat = (!hasBuyerPan && type == SalesInvoiceType.ABBREVIATED_TAX_INVOICE)
                ? "SCHEDULE_6"
                : "SCHEDULE_5";
        return toResponse(invoice, defaultFormat);
    }

    public SalesInvoiceResponse toResponse(SalesInvoice invoice, String billFormat) {
        List<SalesInvoiceLineResponse> lineResponses = invoice.getLines().stream()
                .map(this::toLineResponse)
                .toList();

        return new SalesInvoiceResponse(
                invoice.getId(),
                invoice.getTenantId(),
                invoice.getCompanyId(),
                invoice.getInvoiceNumber(),
                invoice.getFiscalYearId(),
                invoice.getBranchId(),
                invoice.getSalesOrderId(),
                invoice.getSoNumber(),
                invoice.getDeliveryId(),
                invoice.getDeliveryNumber(),
                invoice.getCustomerId(),
                invoice.getCustomerCode(),
                invoice.getCustomerName(),
                invoice.getCustomerPanNumber(),
                invoice.getInvoiceDate(),
                invoice.getInvoiceDateNp(),
                invoice.getTransactionDate() != null ? invoice.getTransactionDate() : invoice.getInvoiceDate(),
                invoice.getTransactionDateNp() != null && !invoice.getTransactionDateNp().isBlank()
                        ? invoice.getTransactionDateNp()
                        : invoice.getInvoiceDateNp(),
                invoice.getDueDate(),
                invoice.getIsTaxInvoice(),
                invoice.getInvoiceType() != null ? invoice.getInvoiceType() : SalesInvoiceType.TAX_INVOICE,
                invoice.getCurrency(),
                invoice.getStatus(),
                invoice.getSubtotalAmount(),
                invoice.getTaxableAmount(),
                invoice.getExemptAmount(),
                invoice.getZeroRatedAmount(),
                invoice.getVatAmount(),
                invoice.getTotalAmount(),
                invoice.getPaidAmount(),
                invoice.getBalanceAmount(),
                invoice.getNotes(),
                resolvePaymentMethod(invoice),
                lineResponses,
                invoice.getIssuedAt(),
                invoice.getIssuedBy(),
                invoice.getCreatedAt(),
                invoice.getPrintCount() != null ? invoice.getPrintCount() : 0,
                invoice.getFirstPrintedAt(),
                invoice.getPrintedBy(),
                invoice.getLastPrintedAt(),
                invoice.getLastPrintedBy(),
                invoice.getPrintPaperSize(),
                billFormat != null && !billFormat.isBlank() ? billFormat : "SCHEDULE_5",
                invoice.getVersion(),
                invoice.getExciseAmount() != null ? invoice.getExciseAmount() : java.math.BigDecimal.ZERO
        );
    }

    private String resolvePaymentMethod(SalesInvoice invoice) {
        if (invoice.getPaymentMethod() != null && !invoice.getPaymentMethod().isBlank()) {
            return invoice.getPaymentMethod();
        }
        if (invoice.getStatus() == com.erp.business.sales.invoice.domain.SalesInvoiceStatus.PAID) {
            return "CASH";
        }
        if (invoice.getStatus() == com.erp.business.sales.invoice.domain.SalesInvoiceStatus.PARTIALLY_PAID) {
            return "PARTIAL";
        }
        return "CREDIT";
    }

    private SalesInvoiceLineResponse toLineResponse(SalesInvoiceLine line) {
        return new SalesInvoiceLineResponse(
                line.getId(),
                line.getLineNumber(),
                line.getItemId(),
                line.getItemCode(),
                line.getItemName(),
                line.getUomCode(),
                line.getQuantity(),
                line.getUnitPrice(),
                line.getDiscountPercentage(),
                line.getVatType(),
                line.getVatRate(),
                line.getLineAmount(),
                line.vatAmount(),
                line.getExciseAmount() != null ? line.getExciseAmount() : java.math.BigDecimal.ZERO,
                line.getDescription(),
                line.getBatchNumber(),
                line.getExpiryDate(),
                line.getSerialNumber(),
                line.getWarrantyUntil(),
                line.getFreeQty() != null ? line.getFreeQty() : java.math.BigDecimal.ZERO
        );
    }
}
