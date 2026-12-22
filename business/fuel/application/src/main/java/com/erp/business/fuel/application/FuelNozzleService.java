package com.erp.business.fuel.application;

import com.erp.business.fuel.domain.FuelNozzle;
import com.erp.business.fuel.domain.FuelTank;
import com.erp.business.fuel.dto.FuelDtos.FuelNozzleResponse;
import com.erp.business.fuel.dto.FuelDtos.SaveFuelNozzleRequest;
import com.erp.business.fuel.infrastructure.persistence.FuelNozzleRepository;
import com.erp.business.fuel.infrastructure.persistence.FuelTankRepository;
import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FuelNozzleService {

    private final FuelNozzleRepository nozzleRepository;
    private final FuelTankRepository tankRepository;
    private final FuelMeterShiftService fuelMeterShiftService;
    private final ItemService itemService;
    private final BranchScopeGuard branchScopeGuard;
    private final BranchRepository branchRepository;
    private final BusinessContextAccessor businessContext;

    @Transactional(readOnly = true)
    public List<FuelNozzleResponse> listNozzles(Long branchId, boolean includeAllBranches) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();
        Long resolvedBranch = branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(branchId, includeAllBranches);

        Map<Long, FuelTank> tankMap = tankRepository.findAllScoped(tenantId, companyId, resolvedBranch).stream()
                .collect(Collectors.toMap(FuelTank::getId, t -> t));
        Map<Long, String> branchNames = branchRepository.findByTenantIdAndCompanyId(tenantId, companyId).stream()
                .collect(Collectors.toMap(b -> b.getId(), b -> b.getBranchName(), (a, b) -> a));

        return nozzleRepository.findAllScoped(tenantId, companyId, resolvedBranch).stream()
                .map(n -> toResponse(n, tankMap.get(n.getTankId()), branchNames.get(n.getBranchId())))
                .toList();
    }

    @Transactional
    public FuelNozzleResponse createNozzle(SaveFuelNozzleRequest request) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();
        Long branchId = branchScopeGuard.resolveWritableBranch(request.branchId());

        String normalizedCode = request.code().trim().toUpperCase();
        if (nozzleRepository.existsByTenantIdAndCompanyIdAndBranchIdAndCode(tenantId, companyId, branchId, normalizedCode)) {
            throw new IllegalArgumentException("Fuel nozzle code already exists in this branch: " + normalizedCode);
        }

        FuelTank tank = tankRepository.findByIdAndTenantIdAndCompanyId(request.tankId(), tenantId, companyId)
                .orElseThrow(() -> new EntityNotFoundException("Fuel tank not found: " + request.tankId()));
        if (!tank.getBranchId().equals(branchId)) {
            throw new IllegalArgumentException("Selected tank belongs to a different branch");
        }

        Long fuelItemId = request.fuelItemId() != null ? request.fuelItemId() : tank.getFuelItemId();
        itemService.findById(fuelItemId)
                .orElseThrow(() -> new IllegalArgumentException("Fuel item not found: " + fuelItemId));

        FuelNozzle nozzle = FuelNozzle.create(
                tenantId,
                companyId,
                branchId,
                normalizedCode,
                request.name(),
                request.dispenserName(),
                tank.getId(),
                fuelItemId,
                request.currentMeterReading(),
                request.unitPrice()
        );
        FuelNozzle saved = nozzleRepository.save(nozzle);
        String branchName = branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, branchId)
                .map(b -> b.getBranchName())
                .orElse(null);
        return toResponse(saved, tank, branchName);
    }

    @Transactional
    public FuelNozzleResponse updateNozzle(Long id, SaveFuelNozzleRequest request) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();

        FuelNozzle nozzle = nozzleRepository.findByIdAndTenantIdAndCompanyId(id, tenantId, companyId)
                .orElseThrow(() -> new EntityNotFoundException("Fuel nozzle not found: " + id));
        branchScopeGuard.assertEntityBranchAccess(nozzle.getBranchId());

        FuelTank tank = tankRepository.findByIdAndTenantIdAndCompanyId(request.tankId(), tenantId, companyId)
                .orElseThrow(() -> new EntityNotFoundException("Fuel tank not found: " + request.tankId()));
        if (!tank.getBranchId().equals(nozzle.getBranchId())) {
            throw new IllegalArgumentException("Selected tank belongs to a different branch");
        }

        Long fuelItemId = request.fuelItemId() != null ? request.fuelItemId() : tank.getFuelItemId();
        nozzle.updateDetails(
                request.name(),
                request.dispenserName(),
                tank.getId(),
                fuelItemId,
                request.currentMeterReading(),
                request.unitPrice(),
                request.isActive()
        );
        FuelNozzle saved = nozzleRepository.save(nozzle);
        fuelMeterShiftService.syncOpenShiftNozzlePrice(
                tenantId, companyId, saved.getBranchId(), saved.getId(), saved.getUnitPrice());
        String branchName = branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, saved.getBranchId())
                .map(b -> b.getBranchName())
                .orElse(null);
        return toResponse(saved, tank, branchName);
    }

    private FuelNozzleResponse toResponse(FuelNozzle nozzle, FuelTank tank, String branchName) {
        ItemService.ItemResponse item = itemService.findById(nozzle.getFuelItemId()).orElse(null);
        return new FuelNozzleResponse(
                nozzle.getId(),
                nozzle.getBranchId(),
                branchName,
                nozzle.getCode(),
                nozzle.getName(),
                nozzle.getDispenserName(),
                nozzle.getTankId(),
                tank != null ? tank.getCode() : null,
                tank != null ? tank.getName() : null,
                nozzle.getFuelItemId(),
                item != null ? item.getName() : null,
                item != null ? item.getSku() : null,
                nozzle.getCurrentMeterReading(),
                nozzle.getUnitPrice(),
                nozzle.getIsActive()
        );
    }
}
