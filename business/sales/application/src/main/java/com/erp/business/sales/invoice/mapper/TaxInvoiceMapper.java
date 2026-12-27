package com.erp.business.sales.invoice.mapper;

import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceLine;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.domain.SalesInvoiceType;
import com.erp.business.sales.invoice.dto.TaxInvoiceLineView;
import com.erp.business.sales.invoice.dto.TaxInvoiceView;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Builds the printable IRD tax-invoice view from the {@link SalesInvoice}
 * aggregate, including the verification QR payload.
 *
 * <p>Seller identity (name, PAN, address) is supplied by the caller from the
 * issuing company's IRD profile, because the company master is not owned by this
 * service; everything else is derived from the invoice.
 */
@Component
public class TaxInvoiceMapper {

    /**
     * Builds the tax-invoice view. Seller fields are passed in from the company
     * profile; a null seller PAN is rendered as an empty string so the QR stays
     * well-formed until the profile is completed.
     */
    public TaxInvoiceView toView(SalesInvoice invoice,
                                 String sellerName, String sellerPan, String sellerAddress,
                                 String buyerAddress) {
        return toView(invoice, sellerName, sellerPan, sellerAddress, buyerAddress, null, null);
    }

    public TaxInvoiceView toView(SalesInvoice invoice,
                                 String sellerName, String sellerPan, String sellerAddress,
                                 String buyerAddress,
                                 String fiscalYear,
                                 String paymentMethod) {
        List<TaxInvoiceLineView> lineViews = invoice.getLines().stream()
                .map(this::toLineView)
                .toList();

        String documentTitle = invoice.getInvoiceType() == SalesInvoiceType.ABBREVIATED_TAX_INVOICE
                ? "Abbreviated Tax Invoice"
                : Boolean.TRUE.equals(invoice.getIsTaxInvoice())
                ? "Tax Invoice" : "Invoice";

        BigDecimal totalDiscount = invoice.getLines().stream()
                .map(l -> {
                    BigDecimal gross = l.getQuantity().multiply(l.getUnitPrice());
                    return gross.multiply(l.getDiscountPercentage() != null ? l.getDiscountPercentage() : BigDecimal.ZERO)
                            .divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
                })
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal taxableAmount = invoice.getTaxableAmount() != null
                ? invoice.getTaxableAmount() : BigDecimal.ZERO;
        BigDecimal exemptAmount = (invoice.getExemptAmount() != null ? invoice.getExemptAmount() : BigDecimal.ZERO)
                .add(invoice.getZeroRatedAmount() != null ? invoice.getZeroRatedAmount() : BigDecimal.ZERO);

        String resolvedPaymentMethod = paymentMethod;
        if (resolvedPaymentMethod == null || resolvedPaymentMethod.isBlank()) {
            if (invoice.getPaymentMethod() != null && !invoice.getPaymentMethod().isBlank()) {
                resolvedPaymentMethod = invoice.getPaymentMethod();
            } else if (invoice.getStatus() == SalesInvoiceStatus.PAID) {
                resolvedPaymentMethod = "CASH";
            } else if (invoice.getStatus() == SalesInvoiceStatus.PARTIALLY_PAID) {
                resolvedPaymentMethod = "PARTIAL";
            } else {
                resolvedPaymentMethod = "CREDIT";
            }
        }

        boolean isDraft = invoice.getStatus() == SalesInvoiceStatus.DRAFT;
        String displayInvoiceNumber = isDraft && invoice.isDraftNumber()
                ? "Draft"
                : invoice.getInvoiceNumber();
        String qrPayload = isDraft ? "" : buildQrPayload(invoice, sellerPan);
        java.time.Instant transactionDate = invoice.getIssuedAt() != null
                ? invoice.getIssuedAt()
                : invoice.getCreatedAt();

        return new TaxInvoiceView(
                documentTitle,
                nullToEmpty(sellerName),
                nullToEmpty(sellerPan),
                nullToEmpty(sellerAddress),
                invoice.getCustomerName(),
                nullToEmpty(invoice.getCustomerPanNumber()),
                nullToEmpty(buyerAddress),
                displayInvoiceNumber,
                invoice.getInvoiceDate(),
                invoice.getInvoiceDateNp(),
                invoice.getStatus(),
                invoice.getCurrency(),
                lineViews,
                invoice.getSubtotalAmount(),
                totalDiscount,
                taxableAmount,
                exemptAmount,
                invoice.getVatAmount(),
                invoice.getTotalAmount(),
                fiscalYear != null && !fiscalYear.isBlank() ? fiscalYear : "081/82",
                resolvedPaymentMethod,
                qrPayload,
                invoice.getPrintCount() != null ? invoice.getPrintCount() : 0,
                invoice.getFirstPrintedAt(),
                invoice.getPrintedBy(),
                invoice.getIssuedAt(),
                invoice.getIssuedBy(),
                transactionDate
        );
    }

    private TaxInvoiceLineView toLineView(SalesInvoiceLine line) {
        return new TaxInvoiceLineView(
                line.getLineNumber(),
                line.getHsCode(),
                line.getItemCode(),
                line.getItemName(),
                line.getUomCode(),
                line.getQuantity(),
                line.getUnitPrice(),
                line.getDiscountPercentage(),
                line.getVatType(),
                line.getVatRate(),
                line.getLineAmount(),
                line.vatAmount()
        );
    }

    /**
     * A compact, pipe-delimited encoding of the invoice's reconcilable figures for
     * the printed QR code. Field order is fixed so a scanner can parse it
     * deterministically; the seller PAN is included once the company profile
     * carries it.
     */
    private String buildQrPayload(SalesInvoice invoice, String sellerPan) {
        return String.join("|",
                nullToEmpty(sellerPan),
                nullToEmpty(invoice.getCustomerPanNumber()),
                invoice.getInvoiceNumber(),
                invoice.getInvoiceDateNp(),
                invoice.getSubtotalAmount().toPlainString(),
                invoice.getVatAmount().toPlainString(),
                invoice.getTotalAmount().toPlainString());
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
