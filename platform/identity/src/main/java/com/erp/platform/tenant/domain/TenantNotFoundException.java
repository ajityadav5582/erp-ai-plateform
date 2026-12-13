package com.erp.platform.tenant.domain;

import com.erp.platform.common.exception.BaseApiException;
import org.springframework.http.HttpStatus;

import java.util.UUID;

/**
 * Exception thrown when a tenant is not found.
 *
 * @since 1.0.0
 */
public class TenantNotFoundException extends BaseApiException {

    private static final long serialVersionUID = 1L;

    public TenantNotFoundException(Long id) {
        super(HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "Tenant not found with id: " + id);
    }

    public TenantNotFoundException(UUID tenantId) {
        super(HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "Tenant not found with tenantId: " + tenantId);
    }

    public TenantNotFoundException(String tenantCode) {
        super(HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "Tenant not found with tenantCode: " + tenantCode);
    }
}
