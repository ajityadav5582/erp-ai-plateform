package com.erp.business.inventory.items.barcode;

public interface InStoreBarcodeService {

    /**
     * Atomically allocates and formats a unique, non-reusable in-store EAN-13 barcode
     * starting with the {@code 20...} internal prefix for the given tenant and company.
     */
    String generateNextEan13(Long tenantId, Long companyId);
}
