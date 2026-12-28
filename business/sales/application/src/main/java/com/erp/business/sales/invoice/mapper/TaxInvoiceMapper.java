package com.erp.business.sales.invoice.mapper;

import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceLine;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.domain.SalesInvoiceType;
import com.erp.business.sales.invoice.dto.TaxInvoiceLineView;
import com.erp.business.sales.invoice.dto.TaxInvoiceView;
import com.erp.business.sales.salesreturn.domain.ReturnStatus;
import com.erp.business.sales.salesreturn.domain.SalesReturn;
import com.erp.business.sales.salesreturn.domain.SalesReturnLine;
import com.erp.platform.identity.application.CompanyInvoiceSettingsServiceImpl;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * Builds the printable IRD tax-invoice view from the {@link SalesInvoice}
 * aggregate (and credit note view from {@link SalesReturn}), including the verification QR payload.
 *
 * <p>Seller identity (name, PAN, address) is supplied by the caller from the
 * issuing company's IRD profile, because the company master is not owned by this
 * service; everything else is derived from the invoice or return.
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
        String docType = invoice.getInvoiceType() != null
                ? invoice.getInvoiceType().name()
                : (Boolean.TRUE.equals(invoice.getIsTaxInvoice()) ? "TAX_INVOICE" : "INVOICE");
        String defaultFormat = CompanyInvoiceSettingsServiceImpl.resolveEffectiveFormat(
                null, invoice.getCustomerPanNumber(), docType, invoice.getTotalAmount());
        return toView(invoice, sellerName, sellerPan, sellerAddress, buyerAddress,
                fiscalYear, paymentMethod, defaultFormat);
    }

    public TaxInvoiceView toView(SalesInvoice invoice,
                                 String sellerName, String sellerPan, String sellerAddress,
                                 String buyerAddress,
                                 String fiscalYear,
                                 String paymentMethod,
                                 String billFormat) {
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
        LocalDate transactionDate = invoice.getTransactionDate() != null
                ? invoice.getTransactionDate()
                : invoice.getInvoiceDate();
        String transactionDateNp = invoice.getTransactionDateNp() != null && !invoice.getTransactionDateNp().isBlank()
                ? invoice.getTransactionDateNp()
                : invoice.getInvoiceDateNp();

        String docType = invoice.getInvoiceType() != null
                ? invoice.getInvoiceType().name()
                : (Boolean.TRUE.equals(invoice.getIsTaxInvoice()) ? "TAX_INVOICE" : "INVOICE");
        boolean hasBuyerPan = invoice.getCustomerPanNumber() != null && !invoice.getCustomerPanNumber().isBlank();
        String resolvedBillFormat = hasBuyerPan
                ? "SCHEDULE_5"
                : (billFormat != null && !billFormat.isBlank()
                ? billFormat
                : CompanyInvoiceSettingsServiceImpl.resolveEffectiveFormat(
                        null, invoice.getCustomerPanNumber(), docType, invoice.getTotalAmount()));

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
                transactionDate,
                transactionDateNp,
                invoice.getPrintPaperSize(),
                resolvedBillFormat,
                null,
                null,
                null,
                null,
                null,
                null,
                "MEDIUM",
                false,
                false,
                false,
                invoice.getExciseAmount() != null ? invoice.getExciseAmount() : BigDecimal.ZERO
        );
    }

    /**
     * Builds a Schedule 5 Credit Note printable view for a {@link SalesReturn},
     * always enforcing {@code SCHEDULE_5} per Nepal IRD rules and carrying the
     * referenced original invoice number and date (AD/BS).
     */
    public TaxInvoiceView toCreditNoteView(SalesReturn salesReturn,
                                           SalesInvoice originalInvoice,
                                           String sellerName, String sellerPan, String sellerAddress,
                                           String buyerAddress,
                                           String fiscalYear) {
        List<TaxInvoiceLineView> lineViews = salesReturn.getLines().stream()
                .map(this::toReturnLineView)
                .toList();

        BigDecimal taxableAmount = salesReturn.getLines().stream()
                .filter(l -> l.getVatRate() != null && l.getVatRate().compareTo(BigDecimal.ZERO) > 0)
                .map(l -> l.getLineAmount() != null ? l.getLineAmount() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal exemptAmount = salesReturn.getLines().stream()
                .filter(l -> l.getVatRate() == null || l.getVatRate().compareTo(BigDecimal.ZERO) <= 0)
                .map(l -> l.getLineAmount() != null ? l.getLineAmount() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        SalesInvoiceStatus mappedStatus = switch (salesReturn.getStatus()) {
            case DRAFT -> SalesInvoiceStatus.DRAFT;
            case CANCELLED -> SalesInvoiceStatus.CANCELLED;
            case POSTED -> SalesInvoiceStatus.ISSUED;
        };

        boolean isDraft = salesReturn.getStatus() == ReturnStatus.DRAFT;
        String qrPayload = isDraft ? "" : String.join("|",
                nullToEmpty(sellerPan),
                nullToEmpty(salesReturn.getCustomerPanNumber()),
                salesReturn.getCreditNoteNumber(),
                nullToEmpty(salesReturn.getReturnDateNp()),
                salesReturn.getSubtotalAmount().toPlainString(),
                salesReturn.getVatAmount().toPlainString(),
                salesReturn.getTotalAmount().toPlainString());

        String resolvedFormat = CompanyInvoiceSettingsServiceImpl.resolveEffectiveFormat(
                null, salesReturn.getCustomerPanNumber(), "CREDIT_NOTE", salesReturn.getTotalAmount());

        String currency = originalInvoice != null && originalInvoice.getCurrency() != null
                ? originalInvoice.getCurrency()
                : "NPR";
        LocalDate origDateAd = originalInvoice != null ? originalInvoice.getInvoiceDate() : null;
        String origDateNp = originalInvoice != null ? originalInvoice.getInvoiceDateNp() : null;

        return new TaxInvoiceView(
                "Credit Note",
                nullToEmpty(sellerName),
                nullToEmpty(sellerPan),
                nullToEmpty(sellerAddress),
                salesReturn.getCustomerName(),
                nullToEmpty(salesReturn.getCustomerPanNumber()),
                nullToEmpty(buyerAddress),
                salesReturn.getCreditNoteNumber(),
                salesReturn.getReturnDate(),
                salesReturn.getReturnDateNp(),
                mappedStatus,
                currency,
                lineViews,
                salesReturn.getSubtotalAmount(),
                BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                taxableAmount,
                exemptAmount,
                salesReturn.getVatAmount(),
                salesReturn.getTotalAmount(),
                fiscalYear != null && !fiscalYear.isBlank() ? fiscalYear : "081/82",
                "CREDIT_NOTE",
                qrPayload,
                0,
                null,
                null,
                salesReturn.getPostedAt(),
                salesReturn.getPostedBy(),
                salesReturn.getReturnDate(),
                salesReturn.getReturnDateNp(),
                "A4",
                resolvedFormat,
                salesReturn.getInvoiceNumber(),
                origDateAd,
                origDateNp,
                salesReturn.getReason()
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
                line.vatAmount(),
                line.getExciseAmount() != null ? line.getExciseAmount() : BigDecimal.ZERO,
                line.getBatchNumber(),
                line.getExpiryDate(),
                line.getSerialNumber(),
                line.getWarrantyUntil()
        );
    }

    private TaxInvoiceLineView toReturnLineView(SalesReturnLine line) {
        return new TaxInvoiceLineView(
                line.getLineNumber(),
                null,
                line.getItemCode(),
                line.getItemName(),
                line.getUomCode(),
                line.getQuantity(),
                line.getUnitPrice(),
                BigDecimal.ZERO,
                line.getVatType(),
                line.getVatRate(),
                line.getLineAmount(),
                line.vatAmount(),
                BigDecimal.ZERO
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
