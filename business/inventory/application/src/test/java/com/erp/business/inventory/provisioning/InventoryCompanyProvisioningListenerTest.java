package com.erp.business.inventory.provisioning;

import com.erp.platform.shared.event.CompanyCreatedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class InventoryCompanyProvisioningListenerTest {

    @Test
    @DisplayName("onCompanyCreated handles a valid company creation event without error")
    void onCompanyCreated_handlesValidEvent() {
        InventoryCompanyProvisioningListener listener = new InventoryCompanyProvisioningListener();

        // Should not throw
        listener.onCompanyCreated(new CompanyCreatedEvent(
                1L, 99L, "PAN-99", "Himalayan Kitchen", "123456789", true, "RESTAURANT", 5L));
    }

    @Test
    @DisplayName("onCompanyCreated ignores events with missing tenant or company id")
    void onCompanyCreated_ignoresMissingScope() {
        InventoryCompanyProvisioningListener listener = new InventoryCompanyProvisioningListener();

        // Null tenant id — should be ignored
        listener.onCompanyCreated(new CompanyCreatedEvent(
                null, 99L, "PAN-99", "Himalayan Kitchen", "123456789", true, "RESTAURANT", 5L));

        // Null company id — should be ignored
        listener.onCompanyCreated(new CompanyCreatedEvent(
                1L, null, "PAN-99", "Himalayan Kitchen", "123456789", true, "RESTAURANT", 5L));

        // Null event — should be ignored
        listener.onCompanyCreated(null);
    }
}
