package com.erp.platform.shared.event;

import java.io.Serializable;

/**
 * Domain event published when a new company is created in the identity module.
 * Used by downstream modules (such as Finance) to provision company defaults
 * like Chart of Accounts and Finance Configuration.
 */
public record CompanyCreatedEvent(
        Long tenantId,
        Long companyId,
        String companyCode,
        String companyName,
        String panNumber,
        boolean vatRegistered,
        String businessType,
        Long creatorUserId
) implements Serializable {
    private static final long serialVersionUID = 1L;
}

