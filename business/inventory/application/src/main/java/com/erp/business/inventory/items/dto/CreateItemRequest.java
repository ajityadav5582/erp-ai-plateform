package com.erp.business.inventory.items.dto;

import com.erp.business.inventory.domain.ExciseType;
import com.erp.business.inventory.domain.ItemType;
import com.erp.business.inventory.domain.TaxabilityType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateItemRequest(
        @NotBlank(message = "Item SKU is required")
        @Size(min = 1, max = 100, message = "SKU must be between 1 and 100 characters")
        String sku,

        @Size(max = 100, message = "Barcode must not exceed 100 characters")
        String barcode,

        @Size(max = 20, message = "HS Code must not exceed 20 characters")
        String hsCode,

        @NotBlank(message = "English item name is required")
        @Size(min = 1, max = 255, message = "English item name must be between 1 and 255 characters")
        String nameEn,

        @Size(max = 255, message = "Nepali item name must not exceed 255 characters")
        String nameNp,

        String descriptionEn,
        String descriptionNp,

        Long categoryId,
        Long brandId,
        String genericName,
        String rackLocation,
        Boolean isPrescriptionRequired,
        Boolean isSerialTracked,
        Integer warrantyMonths,
        java.util.List<String> additionalBarcodes,

        @NotNull(message = "Primary UOM ID is required")
        Long uomId,

        ItemType itemType,
        TaxabilityType taxabilityType,
        BigDecimal vatRate,

        ExciseType exciseType,
        BigDecimal exciseRate,
        BigDecimal exciseAmount,

        @DecimalMin(value = "0.0", message = "Selling price must not be negative")
        BigDecimal sellingPrice,

        BigDecimal wholesalePrice,
        BigDecimal minSellingPrice,

        Long secondaryUomId,
        BigDecimal conversionFactor,

        BigDecimal purchasePrice,
        BigDecimal mrp,

        Boolean isVatInclusive,
        Boolean isInventoryTracked,
        Boolean isBatchTracked,
        Boolean isExpiryTracked,
        BigDecimal minStockLevel,
        BigDecimal reorderLevel,
        BigDecimal reorderQuantity,

        /**
         * Whether this item may be added to a Purchase Order or Requisition.
         * When null, defaults are derived from itemType (e.g. RAW_MATERIAL → true).
         */
        Boolean isPurchasable,

        /**
         * Whether this item may be added to a Sales Invoice, Sales Order, or POS transaction.
         * When null, defaults are derived from itemType (e.g. FINISHED_GOODS → true).
         */
        Boolean isSellable,

        /**
         * Whether this item may be used as a component inside a Recipe / Bill of Materials.
         * When null, defaults are derived from itemType (e.g. RAW_MATERIAL → true).
         */
        Boolean isComponent,

        /**
         * Whether this item is the output of a Recipe / Bill of Materials.
         * When null, defaults are derived from itemType (e.g. FINISHED_GOODS → true).
         */
        Boolean isManufactured,

        /**
         * Optional opening stock balance on creation.
         */
        @DecimalMin(value = "0.0", message = "Opening quantity must not be negative")
        BigDecimal openingQuantity,

        @DecimalMin(value = "0.0", message = "Opening cost price must not be negative")
        BigDecimal openingCostPrice,

        Long openingWarehouseId
) {
}
