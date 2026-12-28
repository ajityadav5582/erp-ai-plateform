package com.erp.business.pos.domain;

/**
 * Nepal IRD invoice type persisted on POS transactions.
 */
public enum PosInvoiceType {
    /** Full Schedule 5 tax invoice. */
    TAX_INVOICE,
    /** Schedule 6 abbreviated tax invoice (capped at 10,000 NPR, no excise duty). */
    ABBREVIATED_TAX_INVOICE,
    /** Non-VAT registered entity Section 15 cash bill / PAN invoice. */
    PAN_INVOICE
}
