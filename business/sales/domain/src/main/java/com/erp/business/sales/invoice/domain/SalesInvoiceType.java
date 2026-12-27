package com.erp.business.sales.invoice.domain;

/**
 * Nepal IRD sales invoice classification.
 */
public enum SalesInvoiceType {
    /** Full Schedule 5 tax invoice with buyer details. */
    TAX_INVOICE,
    /** Schedule 6 abbreviated tax invoice (capped at 10,000 NPR, no excise duty). */
    ABBREVIATED_TAX_INVOICE
}
