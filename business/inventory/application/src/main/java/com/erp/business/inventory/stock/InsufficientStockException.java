package com.erp.business.inventory.stock;

import com.erp.platform.common.exception.BaseApiException;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;

/**
 * Thrown when an outbound stock movement would take a warehouse's on-hand
 * quantity below zero and the warehouse does not allow negative stock.
 *
 * <p>Extends {@link BaseApiException} with HTTP 422 so every entry point (Inventory
 * stock-movement API, POS checkout, Sales delivery) surfaces a structured
 * {@code ApiError} naming the short item and warehouse rather than failing with 500.
 */
public class InsufficientStockException extends BaseApiException {

    private static final long serialVersionUID = 1L;

    public InsufficientStockException(String itemSku, String warehouseCode,
                                      BigDecimal requested, BigDecimal onHand) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_STOCK", String.format(
                "Insufficient stock for item %s at %s: requested %s, on hand %s",
                itemSku, warehouseCode, requested, onHand));
    }
}
