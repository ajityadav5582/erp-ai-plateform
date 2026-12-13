package com.erp.platform.business.inventory;

import java.util.Optional;

/**
 * Shared boundary contract allowing Inventory to verify whether another module
 * (such as POS) holds active references to a warehouse before deactivating it.
 */
public interface WarehouseUsageChecker {

    /**
     * Checks whether the given warehouse is currently locked by an active downstream
     * terminal or open operational session.
     *
     * @param tenantId    the tenant id
     * @param companyId   the company id
     * @param warehouseId the warehouse id
     * @return a human-readable blocking reason if deactivation must be refused
     */
    Optional<String> findDeactivationBlockReason(Long tenantId, Long companyId, Long warehouseId);
}
