package com.erp.business.fuel.application;

import com.erp.business.fuel.domain.FuelDipStatus;
import com.erp.business.fuel.domain.FuelTank;
import com.erp.business.fuel.domain.FuelTankDip;
import com.erp.business.fuel.dto.FuelDtos;
import com.erp.business.fuel.infrastructure.persistence.FuelTankDipRepository;
import com.erp.business.fuel.infrastructure.persistence.FuelTankRepository;
import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockAdjustmentPort;
import com.erp.business.inventory.interfaces.stock.StockBalanceService;
import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Fuel tank and dip operations, including reconciliation posting to inventory.
 */
@Service
@RequiredArgsConstructor
public class FuelTankAndDipService {

    private static final BigDecimal VARIANCE_THRESHOLD = new BigDecimal("0.0005");

    private final FuelTankRepository tankRepository;
    private final FuelTankDipRepository dipRepository;
    private final WarehouseService warehouseService;
    private final ItemService itemService;
    private final StockBalanceService stockBalanceService;
    private final StockAdjustmentPort stockAdjustmentPort;
    private final BranchScopeGuard branchScopeGuard;
    private final FuelFiscalYearSupport fiscalYearSupport;
    private final BranchRepository branchRepository;
    private final BusinessContextAccessor businessContext;

    public List<FuelDtos.FuelTankResponse> listTanks(Long branchId, boolean includeAll) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();
        Long resolvedBranchId = branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(branchId, includeAll);
        List<FuelTank> tanks = tankRepository.findAllScoped(tenantId, companyId, resolvedBranchId);
        Map<Long, String> branchNames = loadBranchNames(tenantId, companyId);
        return tanks.stream()
                .map(tank -> toTankResponse(tank, branchNames.getOrDefault(tank.getBranchId(), "")))
                .toList();
    }

    public FuelDtos.FuelTankResponse createTank(FuelDtos.SaveFuelTankRequest request) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();
        Long branchId = branchScopeGuard.resolveWritableBranch(request.branchId());
        String code = request.code().trim().toUpperCase();

        if (tankRepository.existsByTenantIdAndCompanyIdAndBranchIdAndCode(
                tenantId, companyId, branchId, code)) {
            throw new IllegalArgumentException("Fuel tank code already exists: " + code);
        }
        validateTankLinks(branchId, request.warehouseId(), request.fuelItemId());

        BigDecimal onHand = safeOnHand(request.fuelItemId(), request.warehouseId());
        FuelTank tank = FuelTank.create(
                tenantId,
                companyId,
                branchId,
                code,
                request.name(),
                request.fuelItemId(),
                request.warehouseId(),
                request.capacityLiters(),
                onHand
        );
        FuelTank saved = tankRepository.save(tank);

        String branchName = branchRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, branchId)
                .map(branch -> branch.getBranchName())
                .orElse(null);
        return toTankResponse(saved, branchName);
    }

    public FuelDtos.FuelTankResponse updateTank(Long id, FuelDtos.SaveFuelTankRequest request) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();
        FuelTank tank = tankRepository.findByIdAndTenantIdAndCompanyId(id, tenantId, companyId)
                .orElseThrow(() -> new EntityNotFoundException("Fuel tank not found: " + id));
        branchScopeGuard.assertEntityBranchAccess(tank.getBranchId());

        validateTankLinks(tank.getBranchId(), request.warehouseId(), request.fuelItemId());
        tank.updateDetails(
                request.name(),
                request.fuelItemId(),
                request.warehouseId(),
                request.capacityLiters(),
                request.isActive()
        );
        tank.updateBookLiters(safeOnHand(tank.getFuelItemId(), tank.getWarehouseId()));
        FuelTank saved = tankRepository.save(tank);

        String branchName = branchRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, saved.getBranchId())
                .map(branch -> branch.getBranchName())
                .orElse(null);
        return toTankResponse(saved, branchName);
    }

    public List<FuelDtos.FuelTankDipResponse> listTankDips(Long branchId, Long fiscalYearId, boolean includeAll) {
        return listTankDips(branchId, fiscalYearId, includeAll, null);
    }

    public List<FuelDtos.FuelTankDipResponse> listTankDips(
            Long branchId,
            Long fiscalYearId,
            boolean includeAll,
            Long tankId
    ) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();
        Long resolvedBranchId = branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(branchId, includeAll);
        CompanyFiscalYear fiscalYear = fiscalYearSupport.resolveReadableFiscalYear(tenantId, companyId, fiscalYearId);
        Long resolvedFiscalYearId = fiscalYear != null ? fiscalYear.getId() : null;

        Map<Long, FuelTank> tanks = tankRepository.findAllScoped(tenantId, companyId, resolvedBranchId).stream()
                .collect(Collectors.toMap(FuelTank::getId, Function.identity()));
        Map<Long, String> branchNames = loadBranchNames(tenantId, companyId);

        return dipRepository.findAllScoped(tenantId, companyId, resolvedBranchId, resolvedFiscalYearId, tankId).stream()
                .map(dip -> toDipResponse(
                        dip,
                        tanks.get(dip.getTankId()),
                        branchNames.getOrDefault(dip.getBranchId(), "")
                ))
                .toList();
    }

    public FuelDtos.FuelTankDipResponse recordTankDip(FuelDtos.RecordFuelTankDipRequest request) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();
        FuelTank tank = tankRepository.findByIdAndTenantIdAndCompanyId(request.tankId(), tenantId, companyId)
                .orElseThrow(() -> new EntityNotFoundException("Fuel tank not found: " + request.tankId()));
        branchScopeGuard.assertEntityBranchAccess(tank.getBranchId());
        branchScopeGuard.resolveWritableBranch(tank.getBranchId());

        LocalDate dipDate = request.dipDate() != null ? request.dipDate() : LocalDate.now(FuelFiscalYearSupport.NEPAL_ZONE);
        CompanyFiscalYear fiscalYear = fiscalYearSupport.resolveWritableFiscalYear(tenantId, companyId, dipDate);

        BigDecimal physicalLiters = request.physicalLiters() != null ? request.physicalLiters() : BigDecimal.ZERO;
        BigDecimal bookLiters = safeOnHand(tank.getFuelItemId(), tank.getWarehouseId());

        FuelTankDip dip = FuelTankDip.record(
                tenantId,
                companyId,
                tank.getBranchId(),
                fiscalYear.getId(),
                tank.getId(),
                dipDate,
                request.dipMm(),
                physicalLiters,
                bookLiters,
                request.waterLevelMm(),
                request.temperatureC(),
                request.notes()
        );
        FuelTankDip savedDip = dipRepository.save(dip);

        tank.recordDipSnapshot(dip.getDipMm(), dip.getPhysicalLiters(), bookLiters, Instant.now());

        if (Boolean.TRUE.equals(request.postAdjustment())) {
            savedDip = postAdjustmentInternal(tenantId, companyId, tank, dip);
        } else {
            tankRepository.save(tank);
        }

        String branchName = branchRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, tank.getBranchId())
                .map(branch -> branch.getBranchName())
                .orElse(null);
        return toDipResponse(savedDip, tank, branchName);
    }

    public FuelDtos.FuelTankDipResponse postTankDipAdjustment(Long dipId) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();
        FuelTankDip dip = dipRepository.findByIdAndTenantIdAndCompanyId(dipId, tenantId, companyId)
                .orElseThrow(() -> new EntityNotFoundException("Fuel tank dip not found: " + dipId));
        branchScopeGuard.assertEntityBranchAccess(dip.getBranchId());
        branchScopeGuard.resolveWritableBranch(dip.getBranchId());
        fiscalYearSupport.assertFiscalYearWritable(
                tenantId, companyId, dip.getFiscalYearId(), dip.getDipDate());

        FuelTank tank = tankRepository.findByIdAndTenantIdAndCompanyId(dip.getTankId(), tenantId, companyId)
                .orElseThrow(() -> new EntityNotFoundException("Fuel tank not found: " + dip.getTankId()));
        FuelTankDip posted = postAdjustmentInternal(tenantId, companyId, tank, dip);

        String branchName = branchRepository
                .findByTenantIdAndCompanyIdAndId(tenantId, companyId, tank.getBranchId())
                .map(branch -> branch.getBranchName())
                .orElse(null);
        return toDipResponse(posted, tank, branchName);
    }

    private FuelTankDip postAdjustmentInternal(
            Long tenantId,
            Long companyId,
            FuelTank tank,
            FuelTankDip dip
    ) {
        if (dip.getStatus() == FuelDipStatus.POSTED) {
            return dip;
        }

        Long adjustmentId = null;
        BigDecimal variance = dip.getVarianceLiters();
        if (variance != null && variance.abs().compareTo(VARIANCE_THRESHOLD) > 0) {
            String adjustmentType = variance.signum() < 0 ? "DECREASE" : "INCREASE";
            String reason = String.format(
                    "Fuel Tank Dip Reconciliation (%s / %s, Dip %.2f mm)",
                    tank.getCode(),
                    dip.getDipDate(),
                    dip.getDipMm()
            );
            adjustmentId = stockAdjustmentPort.createAndPostAdjustment(
                    tenantId,
                    companyId,
                    new StockAdjustmentPort.AdjustmentRequest(
                            tank.getWarehouseId(),
                            dip.getFiscalYearId(),
                            dip.getDipDate(),
                            "STOCK_TAKE_DISCREPANCY",
                            reason,
                            List.of(new StockAdjustmentPort.AdjustmentLine(
                                    tank.getFuelItemId(),
                                    adjustmentType,
                                    variance.abs().setScale(3, RoundingMode.HALF_UP),
                                    null,
                                    dip.getNotes() != null ? dip.getNotes() : reason
                            ))
                    )
            );
            tank.updateBookLiters(safeOnHand(tank.getFuelItemId(), tank.getWarehouseId()));
        }

        dip.markPosted(adjustmentId);
        tankRepository.save(tank);
        dipRepository.save(dip);
        return dip;
    }

    private void validateTankLinks(Long branchId, Long warehouseId, Long fuelItemId) {
        var warehouse = warehouseService.findById(warehouseId)
                .orElseThrow(() -> new EntityNotFoundException("Warehouse not found: " + warehouseId));
        if (warehouse.getBranchId() != null && !warehouse.getBranchId().equals(branchId)) {
            throw new IllegalArgumentException(
                    "Warehouse " + warehouse.getCode() + " does not belong to branch " + branchId);
        }
        itemService.findById(fuelItemId)
                .orElseThrow(() -> new EntityNotFoundException("Fuel item not found: " + fuelItemId));
    }

    private BigDecimal safeOnHand(Long fuelItemId, Long warehouseId) {
        BigDecimal onHand = stockBalanceService.getOnHand(fuelItemId, warehouseId);
        return onHand != null ? onHand.setScale(3, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP);
    }

    private Map<Long, String> loadBranchNames(Long tenantId, Long companyId) {
        return branchRepository.findByTenantIdAndCompanyId(tenantId, companyId).stream()
                .collect(Collectors.toMap(
                        branch -> branch.getId(),
                        branch -> branch.getBranchName(),
                        (left, right) -> left
                ));
    }

    private FuelDtos.FuelTankResponse toTankResponse(FuelTank tank, String branchName) {
        var warehouse = warehouseService.findById(tank.getWarehouseId()).orElse(null);
        var item = itemService.findById(tank.getFuelItemId()).orElse(null);
        BigDecimal liveStockLiters = safeOnHand(tank.getFuelItemId(), tank.getWarehouseId());

        return new FuelDtos.FuelTankResponse(
                tank.getId(),
                tank.getBranchId(),
                branchName,
                tank.getCode(),
                tank.getName(),
                tank.getFuelItemId(),
                item != null ? item.getName() : null,
                item != null ? item.getSku() : null,
                item != null && item.getUnitCode() != null ? item.getUnitCode() : "LTR",
                tank.getWarehouseId(),
                warehouse != null ? warehouse.getName() : null,
                tank.getCapacityLiters(),
                tank.getCurrentBookLiters(),
                liveStockLiters,
                tank.getLastDipMm(),
                tank.getLastDipLiters(),
                tank.getLastDipAt(),
                tank.getIsActive()
        );
    }

    private FuelDtos.FuelTankDipResponse toDipResponse(
            FuelTankDip dip,
            FuelTank tank,
            String branchName
    ) {
        var item = tank != null ? itemService.findById(tank.getFuelItemId()).orElse(null) : null;

        return new FuelDtos.FuelTankDipResponse(
                dip.getId(),
                dip.getBranchId(),
                dip.getFiscalYearId(),
                branchName,
                dip.getTankId(),
                tank != null ? tank.getCode() : null,
                tank != null ? tank.getName() : null,
                tank != null ? tank.getFuelItemId() : null,
                item != null ? item.getName() : null,
                dip.getDipDate(),
                dip.getDipMm(),
                dip.getPhysicalLiters(),
                dip.getBookLiters(),
                dip.getVarianceLiters(),
                dip.getWaterLevelMm(),
                dip.getTemperatureC(),
                dip.getNotes(),
                dip.getStatus(),
                dip.getStockAdjustmentId(),
                dip.getCreatedAt()
        );
    }
}