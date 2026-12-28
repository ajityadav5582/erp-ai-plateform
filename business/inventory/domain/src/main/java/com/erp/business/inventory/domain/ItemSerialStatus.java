package com.erp.business.inventory.domain;

/**
 * Lifecycle status of an individual serial-tracked unit in stock.
 */
public enum ItemSerialStatus {
    IN_STOCK,
    SOLD,
    RETURNED,
    WRITTEN_OFF
}
