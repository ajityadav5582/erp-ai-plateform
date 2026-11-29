package com.erp.business.inventory.shared.security;

/**
 * Standard permissions for the Inventory and Master Data module.
 */
public final class InventoryPermissions {

    private InventoryPermissions() {}

    // Product / Item
    public static final String PRODUCT_VIEW = "PRODUCT_VIEW";
    public static final String PRODUCT_CREATE = "PRODUCT_CREATE";
    public static final String PRODUCT_UPDATE = "PRODUCT_UPDATE";
    public static final String PRODUCT_DELETE = "PRODUCT_DELETE";

    // Category
    public static final String PRODUCT_CATEGORY_VIEW = "PRODUCT_CATEGORY_VIEW";
    public static final String PRODUCT_CATEGORY_CREATE = "PRODUCT_CATEGORY_CREATE";
    public static final String PRODUCT_CATEGORY_UPDATE = "PRODUCT_CATEGORY_UPDATE";
    public static final String PRODUCT_CATEGORY_DELETE = "PRODUCT_CATEGORY_DELETE";

    // Brand
    public static final String BRAND_VIEW = "BRAND_VIEW";
    public static final String BRAND_CREATE = "BRAND_CREATE";
    public static final String BRAND_UPDATE = "BRAND_UPDATE";
    public static final String BRAND_DELETE = "BRAND_DELETE";

    // Unit
    public static final String UNIT_VIEW = "UNIT_VIEW";
    public static final String UNIT_CREATE = "UNIT_CREATE";
    public static final String UNIT_UPDATE = "UNIT_UPDATE";
    public static final String UNIT_DELETE = "UNIT_DELETE";

    // Warehouse
    public static final String WAREHOUSE_VIEW = "WAREHOUSE_VIEW";
    public static final String WAREHOUSE_CREATE = "WAREHOUSE_CREATE";
    public static final String WAREHOUSE_UPDATE = "WAREHOUSE_UPDATE";
    public static final String WAREHOUSE_DELETE = "WAREHOUSE_DELETE";

    // Vendor / Supplier
    public static final String VENDOR_VIEW = "VENDOR_VIEW";
    public static final String VENDOR_CREATE = "VENDOR_CREATE";
    public static final String VENDOR_UPDATE = "VENDOR_UPDATE";
    public static final String VENDOR_DELETE = "VENDOR_DELETE";

    // Stock & Inventory
    public static final String INVENTORY_VIEW = "INVENTORY_VIEW";
    public static final String INVENTORY_ADJUST = "INVENTORY_ADJUST";
    public static final String STOCK_TRANSFER_VIEW = "STOCK_TRANSFER_VIEW";
    public static final String STOCK_TRANSFER_CREATE = "STOCK_TRANSFER_CREATE";
    public static final String STOCK_TRANSFER_UPDATE = "STOCK_TRANSFER_UPDATE";
    public static final String STOCK_TRANSFER_DELETE = "STOCK_TRANSFER_DELETE";
    public static final String STOCK_TRANSFER_DISPATCH = "STOCK_TRANSFER_DISPATCH";
    public static final String STOCK_TRANSFER_RECEIVE = "STOCK_TRANSFER_RECEIVE";
    public static final String STOCK_TRANSFER_CANCEL = "STOCK_TRANSFER_CANCEL";

    // Tax Rates
    public static final String TAX_RATE_VIEW = "TAX_RATE_VIEW";
    public static final String TAX_RATE_CREATE = "TAX_RATE_CREATE";
    public static final String TAX_RATE_UPDATE = "TAX_RATE_UPDATE";
    public static final String TAX_RATE_DELETE = "TAX_RATE_DELETE";
}
