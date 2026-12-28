package com.erp.business.inventory.items.barcode;

/**
 * Supported paper layouts for printable barcode label PDFs.
 */
public enum BarcodeLabelPaperFormat {
    /** A4 sticker sheet: 3 columns x 8 rows = 24 labels per page (70 x 37 mm each). */
    A4_24UP,
    /** Thermal roll label: 50 x 25 mm single label per page. */
    ROLL_50X25
}
