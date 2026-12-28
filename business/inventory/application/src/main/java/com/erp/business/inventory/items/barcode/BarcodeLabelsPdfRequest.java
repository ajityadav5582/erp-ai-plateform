package com.erp.business.inventory.items.barcode;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record BarcodeLabelsPdfRequest(
        @NotEmpty(message = "At least one item is required for label printing")
        @Valid
        List<LabelItemRequest> items,
        BarcodeLabelPaperFormat paperFormat,
        boolean includePriceWithVat,
        boolean autoGenerateMissing
) {
    public record LabelItemRequest(
            @NotNull(message = "Item id is required")
            Long itemId,
            @Min(value = 1, message = "Label quantity must be at least 1")
            Integer quantity
    ) {
    }
}
