package com.erp.platform.shared.numbering;

/**
 * Central registry of document types that consume a document number.
 *
 * <p>Using an enum (instead of free-form strings) prevents typos from creating
 * phantom counter rows and gives a single place to look up every numbered document
 * family in the platform.
 */
public enum DocumentType {

    // Sales
    SALES_QUOTATION("SALES_QUOTATION", "SQ"),
    SALES_ORDER("SALES_ORDER", "SO"),
    SALES_INVOICE("SALES_INVOICE", "SL"),
    SALES_RETURN("SALES_RETURN", "SR"),
    SALES_DELIVERY("SALES_DELIVERY", "SD"),
    CUSTOMER_RECEIPT("CUSTOMER_RECEIPT", "CR"),

    // POS
    POS_SESSION("POS_SESSION", "SES"),
    POS_TRANSACTION("POS_TRANSACTION", "POS"),

    // Procurement
    PURCHASE_REQUISITION("PURCHASE_REQUISITION", "PR"),
    PURCHASE_ORDER("PURCHASE_ORDER", "PO"),
    GOODS_RECEIPT("GOODS_RECEIPT", "GRN"),
    PURCHASE_INVOICE("PURCHASE_INVOICE", "PI"),
    PURCHASE_RETURN("PURCHASE_RETURN", "PRN"),
    SUPPLIER_PAYMENT("SUPPLIER_PAYMENT", "PAY"),

    // Inventory
    STOCK_TRANSFER("STOCK_TRANSFER", "TRF"),
    STOCK_ADJUSTMENT("STOCK_ADJUSTMENT", "ADJ"),

    // Finance
    JOURNAL_VOUCHER("JOURNAL_VOUCHER", "JV");

    private final String code;
    private final String defaultPrefix;

    DocumentType(String code, String defaultPrefix) {
        this.code = code;
        this.defaultPrefix = defaultPrefix;
    }

    /** Stable string used as the {@code document_type} column value. */
    public String code() {
        return code;
    }

    /** Suggested default prefix for this document family. */
    public String defaultPrefix() {
        return defaultPrefix;
    }

    public static DocumentType fromCode(String code) {
        if (code == null) return null;
        for (DocumentType t : values()) {
            if (t.code.equalsIgnoreCase(code)) return t;
        }
        return null;
    }

    @Override
    public String toString() {
        return code;
    }
}
