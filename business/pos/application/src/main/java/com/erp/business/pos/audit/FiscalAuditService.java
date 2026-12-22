package com.erp.business.pos.audit;

import com.erp.platform.common.tenancy.BranchContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FiscalAuditService {

    private final FiscalAuditLogRepository repository;

    public FiscalAuditService(FiscalAuditLogRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logAction(Long tenantId, Long companyId, String actionType, String entityName,
                          String entityId, Long userId, String userName, String detailsJson, String ipAddress) {
        logAction(tenantId, companyId, BranchContext.getBranchId(), actionType, entityName,
                entityId, userId, userName, detailsJson, ipAddress);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logAction(Long tenantId, Long companyId, Long branchId, String actionType, String entityName,
                          String entityId, Long userId, String userName, String detailsJson, String ipAddress) {
        FiscalAuditLog log = new FiscalAuditLog();
        log.setTenantId(tenantId);
        log.setCompanyId(companyId);
        log.setBranchId(branchId != null ? branchId : BranchContext.getBranchId());
        log.setActionType(actionType);
        log.setEntityName(entityName);
        log.setEntityId(entityId);
        log.setUserId(userId);
        log.setUserName(userName);
        log.setDetailsJson(detailsJson);
        log.setIpAddress(ipAddress);
        repository.save(log);
    }
}
