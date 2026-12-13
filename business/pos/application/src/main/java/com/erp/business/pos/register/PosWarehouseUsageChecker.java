package com.erp.business.pos.register;

import com.erp.business.pos.domain.PosRegister;
import com.erp.business.pos.domain.PosRegisterStatus;
import com.erp.business.pos.register.infrastructure.persistence.PosRegisterRepository;
import com.erp.business.pos.session.infrastructure.persistence.PosSessionRepository;
import com.erp.platform.business.inventory.WarehouseUsageChecker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Prevents Inventory from deactivating a warehouse while an active POS register
 * or open POS session depends on it for checkout stock deductions.
 */
@Component
@RequiredArgsConstructor
public class PosWarehouseUsageChecker implements WarehouseUsageChecker {

    private final PosRegisterRepository registerRepository;
    private final PosSessionRepository sessionRepository;

    @Override
    public Optional<String> findDeactivationBlockReason(Long tenantId, Long companyId, Long warehouseId) {
        if (tenantId == null || companyId == null || warehouseId == null) {
            return Optional.empty();
        }
        if (sessionRepository.existsOpenSessionForWarehouse(tenantId, companyId, warehouseId)) {
            return Optional.of(
                    "Warehouse cannot be deactivated while an open POS session is selling from it. Close the session first.");
        }
        Optional<PosRegister> activeRegister = registerRepository
                .findFirstByTenantIdAndCompanyIdAndWarehouseIdAndStatus(
                        tenantId, companyId, warehouseId, PosRegisterStatus.ACTIVE);
        return activeRegister.map(register ->
                "Warehouse cannot be deactivated because active POS register '"
                        + register.getRegisterCode() + "' (" + register.getRegisterName()
                        + ") deducts stock from it. Deactivate or reassign the register first.");
    }
}
