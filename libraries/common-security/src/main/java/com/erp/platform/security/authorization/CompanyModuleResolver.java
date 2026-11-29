package com.erp.platform.security.authorization;

/**
 * Strategy interface to resolve whether a specific business module
 * (e.g., POS, FINANCE, PROCUREMENT, INVENTORY, SALES) is subscribed/enabled for a company.
 */
public interface CompanyModuleResolver {

    /**
     * Checks if the module is enabled for the company.
     *
     * @param tenantId the active tenant ID
     * @param companyId the active company ID
     * @param moduleName the uppercase module name (e.g. "POS")
     * @return true if enabled or subscribed, false otherwise
     */
    boolean isModuleEnabled(Long tenantId, Long companyId, String moduleName);
}

