package com.erp.business.inventory.provisioning;

import com.erp.platform.shared.event.CompanyCreatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles company creation events for inventory module.
 * No longer auto-seeds units - users load them via "Load Standard/Custom Units" button.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InventoryCompanyProvisioningListener {

    @EventListener
    @Transactional
    public void onCompanyCreated(CompanyCreatedEvent event) {
        if (event == null || event.tenantId() == null || event.companyId() == null) {
            return;
        }
        log.info("Company created, inventory module initialized: {}", event.companyId());
    }
}
