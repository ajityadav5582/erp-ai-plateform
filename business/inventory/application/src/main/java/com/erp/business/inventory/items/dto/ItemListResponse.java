package com.erp.business.inventory.items.dto;

import com.erp.business.inventory.domain.ItemType;
import com.erp.business.inventory.domain.TaxabilityType;

import java.math.BigDecimal;

public record ItemListResponse(
        Long id,
        String sku,
        String barcode,
        String hsCode,
        String nameEn,
        String nameNp,
        Long categoryId,
        String categoryName,
        Long brandId,
        String brandName,
        String genericName,
        String rackLocation,
        Long uomId,
        String uomCode,
        ItemType itemType,
        TaxabilityType taxabilityType,
        BigDecimal vatRate,
        BigDecimal sellingPrice,
        BigDecimal wholesalePrice,
        BigDecimal minSellingPrice,
        String secondaryUomCode,
        BigDecimal conversionFactor,
        BigDecimal purchasePrice,
        BigDecimal mrp,
        /** Whether this item may appear on a Purchase Order or Requisition. */
        Boolean isPurchasable,
        /** Whether this item may appear on a Sales Invoice, Sales Order, or POS transaction. */
        Boolean isSellable,
        /** Whether this item may be used as a Recipe / BOM component. */
        Boolean isComponent,
        /** Whether this item is the finished-product output of a Recipe / BOM. */
        Boolean isManufactured,
        Boolean isPrescriptionRequired,
        Boolean isSerialTracked,
        Integer warrantyMonths,
        Boolean isActive,
        Boolean isBatchTracked,
        Boolean isExpiryTracked
) {
    public ItemListResponse(
            Long id, String sku, String barcode, String hsCode, String nameEn, String nameNp,
            Long categoryId, String categoryName, Long brandId, String brandName,
            String genericName, String rackLocation, Long uomId, String uomCode,
            ItemType itemType, TaxabilityType taxabilityType, BigDecimal vatRate,
            BigDecimal sellingPrice, BigDecimal wholesalePrice, BigDecimal minSellingPrice,
            String secondaryUomCode, BigDecimal conversionFactor, BigDecimal purchasePrice,
            BigDecimal mrp, Boolean isPurchasable, Boolean isSellable, Boolean isComponent,
            Boolean isManufactured, Boolean isPrescriptionRequired, Boolean isSerialTracked,
            Integer warrantyMonths, Boolean isActive
    ) {
        this(id, sku, barcode, hsCode, nameEn, nameNp, categoryId, categoryName, brandId, brandName,
                genericName, rackLocation, uomId, uomCode, itemType, taxabilityType, vatRate,
                sellingPrice, wholesalePrice, minSellingPrice, secondaryUomCode, conversionFactor,
                purchasePrice, mrp, isPurchasable, isSellable, isComponent, isManufactured,
                isPrescriptionRequired, isSerialTracked, warrantyMonths, isActive, false, false);
    }
}
