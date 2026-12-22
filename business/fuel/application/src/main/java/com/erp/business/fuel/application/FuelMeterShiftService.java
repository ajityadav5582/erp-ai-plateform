package com.erp.business.fuel.application;

import com.erp.business.fuel.domain.FuelCreditSlip;
import com.erp.business.fuel.domain.FuelMeterShift;
import com.erp.business.fuel.domain.FuelNozzle;
import com.erp.business.fuel.domain.FuelNozzleShiftReading;
import com.erp.business.fuel.domain.FuelShiftStatus;
import com.erp.business.fuel.domain.FuelTank;
import com.erp.business.fuel.dto.FuelDtos.CloseFuelShiftRequest;
import com.erp.business.fuel.dto.FuelDtos.FuelCreditSlipResponse;
import com.erp.business.fuel.dto.FuelDtos.FuelMeterShiftResponse;
import com.erp.business.fuel.dto.FuelDtos.FuelNozzleReadingResponse;
import com.erp.business.fuel.dto.FuelDtos.OpenFuelShiftRequest;
import com.erp.business.fuel.dto.FuelDtos.RecordFuelCreditSlipRequest;
import com.erp.business.fuel.dto.FuelDtos.SaveNozzleReadingRequest;
import com.erp.business.fuel.infrastructure.persistence.FuelCreditSlipRepository;
import com.erp.business.fuel.infrastructure.persistence.FuelMeterShiftRepository;
import com.erp.business.fuel.infrastructure.persistence.FuelNozzleRepository;
import com.erp.business.fuel.infrastructure.persistence.FuelNozzleShiftReadingRepository;
import com.erp.business.fuel.infrastructure.persistence.FuelTankRepository;
import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockBalanceService;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.sales.interfaces.invoice.FuelCreditInvoicePort;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.FiscalYearContext;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.IdentityFiscalYearContextResolver;
import com.erp.platform.identity.application.security.JwtAuthenticatedUser;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import com.erp.platform.shared.event.PosRecipeCogsPostedEvent;
import com.erp.platform.shared.event.PosSaleCompletedEvent;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FuelMeterShiftService {

    private final FuelMeterShiftRepository shiftRepository;
    private final FuelNozzleShiftReadingRepository readingRepository;
    private final FuelCreditSlipRepository creditSlipRepository;
    private final FuelNozzleRepository nozzleRepository;
    private final FuelTankRepository tankRepository;
    private final ItemService itemService;
    private final StockBalanceService stockBalanceService;
    private final StockMovementService stockMovementService;
    private final FuelCreditInvoicePort creditInvoicePort;
    private final ApplicationEventPublisher eventPublisher;
    private final BranchScopeGuard branchScopeGuard;
    private final FuelFiscalYearSupport fiscalYearSupport;
    private final BranchRepository branchRepository;
    private final BusinessContextAccessor businessContext;

    @Autowired(required = false)
    private PlatformTransactionManager transactionManager;

    @Autowired(required = false)
    private IdentityFiscalYearContextResolver fiscalYearContextResolver;

    @Transactional(readOnly = true)
    public List<FuelMeterShiftResponse> listShifts(Long branchId, boolean includeAllBranches, FuelShiftStatus status) {
        return listShifts(branchId, includeAllBranches, status, null);
    }

    @Transactional(readOnly = true)
    public List<FuelMeterShiftResponse> listShifts(Long branchId, boolean includeAllBranches, FuelShiftStatus status, Long fiscalYearId) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();
        Long resolvedBranch = branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(branchId, includeAllBranches);
        CompanyFiscalYear fy = fiscalYearSupport.resolveReadableFiscalYear(tenantId, companyId, fiscalYearId);
        Long resolvedFiscalYearId = fy != null ? fy.getId() : null;

        Map<Long, String> branchNames = branchRepository.findByTenantIdAndCompanyId(tenantId, companyId).stream()
                .collect(Collectors.toMap(Branch::getId, Branch::getBranchName, (a, b) -> a));
        Map<Long, FuelNozzle> nozzleMap = nozzleRepository.findAllScoped(tenantId, companyId, resolvedBranch).stream()
                .collect(Collectors.toMap(FuelNozzle::getId, n -> n));
        Map<Long, FuelTank> tankMap = tankRepository.findAllScoped(tenantId, companyId, resolvedBranch).stream()
                .collect(Collectors.toMap(FuelTank::getId, t -> t));

        return shiftRepository.findAllScoped(tenantId, companyId, resolvedBranch, status, resolvedFiscalYearId).stream()
                .map(shift -> {
                    List<FuelNozzleShiftReading> readings = readingRepository
                            .findByTenantIdAndCompanyIdAndShiftIdOrderByIdAsc(tenantId, companyId, shift.getId());
                    List<FuelCreditSlip> slips = creditSlipRepository
                            .findByTenantIdAndCompanyIdAndShiftIdOrderByIdAsc(tenantId, companyId, shift.getId());
                    return toResponse(shift, branchNames.get(shift.getBranchId()), readings, slips, nozzleMap, tankMap);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public FuelMeterShiftResponse getShift(Long shiftId) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();
        FuelMeterShift shift = shiftRepository.findByIdAndTenantIdAndCompanyId(shiftId, tenantId, companyId)
                .orElseThrow(() -> new EntityNotFoundException("Fuel meter shift not found: " + shiftId));
        branchScopeGuard.assertEntityBranchAccess(shift.getBranchId());
        return loadFullResponse(tenantId, companyId, shift);
    }

    @Transactional
    public FuelMeterShiftResponse openShift(OpenFuelShiftRequest request) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();
        Long branchId = branchScopeGuard.resolveWritableBranch(request.branchId());

        if (shiftRepository.existsByTenantIdAndCompanyIdAndBranchIdAndStatus(tenantId, companyId, branchId, FuelShiftStatus.OPEN)) {
            throw new IllegalStateException("An OPEN fuel meter shift already exists for this branch. Close it before opening a new one.");
        }

        List<FuelNozzle> activeNozzles = nozzleRepository
                .findByTenantIdAndCompanyIdAndBranchIdAndIsActiveTrueOrderByCodeAsc(tenantId, companyId, branchId);
        if (activeNozzles.isEmpty()) {
            throw new IllegalStateException("No active fuel nozzles configured in this branch. Add nozzles before opening a shift.");
        }

        LocalDate shiftDate = request.shiftDate() != null
                ? request.shiftDate()
                : LocalDate.now(FuelFiscalYearSupport.NEPAL_ZONE);
        CompanyFiscalYear fy = fiscalYearSupport.resolveWritableFiscalYear(tenantId, companyId, shiftDate);

        Branch branch = branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, branchId).orElse(null);
        String branchCode = branch != null && branch.getBranchCode() != null ? branch.getBranchCode() : ("BR" + branchId);
        String fyTag = FuelFiscalYearSupport.formatFiscalCodeTag(fy);
        long nextSeq = shiftRepository.countByTenantIdAndCompanyIdAndFiscalYearIdAndBranchId(
                tenantId, companyId, fy.getId(), branchId) + 1;
        String shiftNumber = String.format("SHF-%s-%s-%05d", branchCode, fyTag, nextSeq);
        while (shiftRepository.existsByTenantIdAndCompanyIdAndShiftNumber(tenantId, companyId, shiftNumber)) {
            nextSeq++;
            shiftNumber = String.format("SHF-%s-%s-%05d", branchCode, fyTag, nextSeq);
        }

        FuelMeterShift shift = FuelMeterShift.open(
                tenantId,
                companyId,
                branchId,
                fy.getId(),
                shiftNumber,
                shiftDate,
                request.shiftName(),
                request.attendantName(),
                resolveUserIdLong(),
                request.notes()
        );
        FuelMeterShift savedShift = shiftRepository.save(shift);

        for (FuelNozzle nozzle : activeNozzles) {
            FuelNozzleShiftReading reading = FuelNozzleShiftReading.initializeForShift(
                    tenantId,
                    companyId,
                    branchId,
                    savedShift.getId(),
                    nozzle.getId(),
                    nozzle.getCurrentMeterReading(),
                    nozzle.getUnitPrice()
            );
            readingRepository.save(reading);
        }

        return loadFullResponse(tenantId, companyId, savedShift);
    }

    @Transactional
    public FuelMeterShiftResponse saveReadings(Long shiftId, List<SaveNozzleReadingRequest> readingRequests) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();

        FuelMeterShift shift = shiftRepository.findByIdAndTenantIdAndCompanyId(shiftId, tenantId, companyId)
                .orElseThrow(() -> new EntityNotFoundException("Fuel meter shift not found: " + shiftId));
        branchScopeGuard.assertEntityBranchAccess(shift.getBranchId());
        branchScopeGuard.resolveWritableBranch(shift.getBranchId());
        if (shift.getStatus() != FuelShiftStatus.OPEN) {
            throw new IllegalStateException("Cannot modify readings on a non-OPEN fuel shift");
        }
        fiscalYearSupport.assertFiscalYearWritable(tenantId, companyId, shift.getFiscalYearId(), shift.getShiftDate());

        applyReadings(tenantId, companyId, shift, readingRequests);
        recomputeAndSaveShiftTotals(tenantId, companyId, shift);
        return loadFullResponse(tenantId, companyId, shift);
    }

    @Transactional
    public void syncOpenShiftNozzlePrice(
            Long tenantId,
            Long companyId,
            Long branchId,
            Long nozzleId,
            BigDecimal newUnitPrice
    ) {
        List<FuelMeterShift> openShifts = shiftRepository.findAllScoped(
                tenantId, companyId, branchId, FuelShiftStatus.OPEN, null);
        for (FuelMeterShift openShift : openShifts) {
            readingRepository.findByTenantIdAndCompanyIdAndShiftIdAndNozzleId(
                            tenantId, companyId, openShift.getId(), nozzleId)
                    .ifPresent(reading -> {
                        reading.updateUnitPrice(newUnitPrice);
                        readingRepository.save(reading);
                        recomputeAndSaveShiftTotals(tenantId, companyId, openShift);
                    });
        }
    }

    @Transactional
    public FuelMeterShiftResponse addCreditSlip(Long shiftId, RecordFuelCreditSlipRequest request) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();

        FuelMeterShift shift = shiftRepository.findByIdAndTenantIdAndCompanyId(shiftId, tenantId, companyId)
                .orElseThrow(() -> new EntityNotFoundException("Fuel meter shift not found: " + shiftId));
        branchScopeGuard.assertEntityBranchAccess(shift.getBranchId());
        branchScopeGuard.resolveWritableBranch(shift.getBranchId());
        if (shift.getStatus() != FuelShiftStatus.OPEN) {
            throw new IllegalStateException("Cannot add credit slips to a closed fuel shift");
        }
        CompanyFiscalYear fy = fiscalYearSupport.assertFiscalYearWritable(
                tenantId, companyId, shift.getFiscalYearId(), shift.getShiftDate());

        itemService.findById(request.fuelItemId())
                .orElseThrow(() -> new IllegalArgumentException("Fuel item not found: " + request.fuelItemId()));

        String slipNo = request.slipNo() != null ? request.slipNo().trim() : "";
        if (slipNo.isEmpty()) {
            Branch branch = branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, shift.getBranchId()).orElse(null);
            String branchCode = branch != null && branch.getBranchCode() != null ? branch.getBranchCode() : ("BR" + shift.getBranchId());
            String fyTag = FuelFiscalYearSupport.formatFiscalCodeTag(fy);
            long slipSeq = creditSlipRepository.countByTenantIdAndCompanyIdAndFiscalYearIdAndBranchId(
                    tenantId, companyId, shift.getFiscalYearId(), shift.getBranchId()) + 1;
            slipNo = String.format("SLP-%s-%s-%05d", branchCode, fyTag, slipSeq);
            while (creditSlipRepository.existsByTenantIdAndCompanyIdAndFiscalYearIdAndBranchIdAndSlipNoIgnoreCase(
                    tenantId, companyId, shift.getFiscalYearId(), shift.getBranchId(), slipNo)) {
                slipSeq++;
                slipNo = String.format("SLP-%s-%s-%05d", branchCode, fyTag, slipSeq);
            }
        } else if (creditSlipRepository.existsByTenantIdAndCompanyIdAndFiscalYearIdAndBranchIdAndSlipNoIgnoreCase(
                tenantId, companyId, shift.getFiscalYearId(), shift.getBranchId(), slipNo)) {
            throw new IllegalArgumentException(
                    "Credit slip number already exists in this branch and fiscal year: " + slipNo);
        }

        FuelCreditSlip slip = FuelCreditSlip.create(
                tenantId,
                companyId,
                shift.getBranchId(),
                shift.getFiscalYearId(),
                shift.getId(),
                slipNo,
                request.customerId(),
                request.vehicleNo(),
                request.driverName(),
                request.fuelItemId(),
                request.liters(),
                request.unitPrice(),
                request.amount(),
                request.notes()
        );
        creditSlipRepository.save(slip);
        recomputeAndSaveShiftTotals(tenantId, companyId, shift);
        return loadFullResponse(tenantId, companyId, shift);
    }

    @Transactional
    public FuelMeterShiftResponse deleteCreditSlip(Long shiftId, Long slipId) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();

        FuelMeterShift shift = shiftRepository.findByIdAndTenantIdAndCompanyId(shiftId, tenantId, companyId)
                .orElseThrow(() -> new EntityNotFoundException("Fuel meter shift not found: " + shiftId));
        branchScopeGuard.assertEntityBranchAccess(shift.getBranchId());
        branchScopeGuard.resolveWritableBranch(shift.getBranchId());
        if (shift.getStatus() != FuelShiftStatus.OPEN) {
            throw new IllegalStateException("Cannot remove credit slips from a closed fuel shift");
        }
        fiscalYearSupport.assertFiscalYearWritable(tenantId, companyId, shift.getFiscalYearId(), shift.getShiftDate());

        FuelCreditSlip slip = creditSlipRepository
                .findByIdAndTenantIdAndCompanyIdAndShiftId(slipId, tenantId, companyId, shiftId)
                .orElseThrow(() -> new EntityNotFoundException("Fuel credit slip not found: " + slipId));
        creditSlipRepository.delete(slip);
        recomputeAndSaveShiftTotals(tenantId, companyId, shift);
        return loadFullResponse(tenantId, companyId, shift);
    }

    @Transactional
    public FuelMeterShiftResponse closeShift(Long shiftId, CloseFuelShiftRequest request) {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();

        FuelMeterShift shift = shiftRepository.findByIdAndTenantIdAndCompanyId(shiftId, tenantId, companyId)
                .orElseThrow(() -> new EntityNotFoundException("Fuel meter shift not found: " + shiftId));
        branchScopeGuard.assertEntityBranchAccess(shift.getBranchId());
        branchScopeGuard.resolveWritableBranch(shift.getBranchId());
        if (shift.getStatus() != FuelShiftStatus.OPEN) {
            throw new IllegalStateException("Fuel shift is already closed: " + shift.getShiftNumber());
        }
        fiscalYearSupport.assertFiscalYearWritable(tenantId, companyId, shift.getFiscalYearId(), shift.getShiftDate());

        if (request.readings() != null && !request.readings().isEmpty()) {
            applyReadings(tenantId, companyId, shift, request.readings());
        }

        List<FuelNozzleShiftReading> readings = readingRepository
                .findByTenantIdAndCompanyIdAndShiftIdOrderByIdAsc(tenantId, companyId, shift.getId());
        if (readings.isEmpty()) {
            throw new IllegalStateException("Cannot close fuel shift with no nozzle readings");
        }
        for (FuelNozzleShiftReading reading : readings) {
            if (reading.getClosingMeter() == null) {
                throw new IllegalStateException("Closing meter must be entered for all nozzles before closing shift");
            }
        }

        recomputeAndSaveShiftTotals(tenantId, companyId, shift);

        Map<Long, FuelNozzle> nozzleMap = nozzleRepository.findAllScoped(tenantId, companyId, shift.getBranchId()).stream()
                .collect(Collectors.toMap(FuelNozzle::getId, n -> n));
        Map<Long, FuelTank> tankMap = tankRepository.findAllScoped(tenantId, companyId, shift.getBranchId()).stream()
                .collect(Collectors.toMap(FuelTank::getId, t -> t));

        for (FuelNozzleShiftReading reading : readings) {
            FuelNozzle nozzle = nozzleMap.get(reading.getNozzleId());
            if (nozzle != null) {
                nozzle.advanceMeterReading(reading.getClosingMeter());
                nozzleRepository.save(nozzle);
            }
        }

        Map<WarehouseItemKey, BigDecimal> netLitersByWarehouseItem = new LinkedHashMap<>();
        for (FuelNozzleShiftReading reading : readings) {
            if (reading.getNetBillableLiters() == null || reading.getNetBillableLiters().signum() <= 0) {
                continue;
            }
            FuelNozzle nozzle = nozzleMap.get(reading.getNozzleId());
            if (nozzle == null) {
                continue;
            }
            FuelTank tank = tankMap.get(nozzle.getTankId());
            if (tank == null) {
                continue;
            }
            WarehouseItemKey key = new WarehouseItemKey(tank.getWarehouseId(), tank.getFuelItemId());
            netLitersByWarehouseItem.merge(key, reading.getNetBillableLiters(), BigDecimal::add);
        }

        BigDecimal totalCogsCost = BigDecimal.ZERO;
        Long fiscalYearId = shift.getFiscalYearId() != null ? shift.getFiscalYearId() : businessContext.findFiscalYearId();
        if (!netLitersByWarehouseItem.isEmpty()) {
            List<StockMovementLineRequest> stockLines = new ArrayList<>();
            for (Map.Entry<WarehouseItemKey, BigDecimal> entry : netLitersByWarehouseItem.entrySet()) {
                WarehouseItemKey key = entry.getKey();
                ItemService.ItemResponse item = itemService.findById(key.fuelItemId()).orElse(null);
                String uom = item != null && item.getUnitCode() != null && !item.getUnitCode().isBlank()
                        ? item.getUnitCode()
                        : "LTR";
                stockLines.add(new StockMovementLineRequest(
                        key.warehouseId(),
                        key.fuelItemId(),
                        uom,
                        entry.getValue().setScale(3, RoundingMode.HALF_UP)
                ));
            }
            var stockBatch = stockMovementService.postIssue(
                    tenantId,
                    companyId,
                    new StockReceiptRequest(
                            "FUEL_SHIFT",
                            shift.getId(),
                            shift.getShiftNumber(),
                            Instant.now(),
                            resolveActorName(),
                            "Fuel meter shift consumption: " + shift.getShiftNumber(),
                            stockLines,
                            shift.getBranchId(),
                            fiscalYearId
                    )
            );
            if (stockBatch != null && stockBatch.totalCost() != null) {
                totalCogsCost = stockBatch.totalCost();
            }

            for (FuelTank tank : tankMap.values()) {
                BigDecimal onHand = stockBalanceService.getOnHand(tank.getFuelItemId(), tank.getWarehouseId());
                if (onHand != null) {
                    tank.updateBookLiters(onHand);
                    tankRepository.save(tank);
                }
            }
        }

        List<FuelCreditSlip> slips = creditSlipRepository
                .findByTenantIdAndCompanyIdAndShiftIdOrderByIdAsc(tenantId, companyId, shift.getId());
        for (FuelCreditSlip slip : slips) {
            if (slip.getSalesInvoiceId() == null) {
                Long invoiceId = creditInvoicePort.createCreditSlipInvoice(
                        tenantId,
                        companyId,
                        new FuelCreditInvoicePort.CreditSlipInvoiceCommand(
                                slip.getCustomerId(),
                                shift.getBranchId(),
                                fiscalYearId,
                                shift.getShiftDate(),
                                slip.getFuelItemId(),
                                slip.getLiters(),
                                slip.getUnitPrice(),
                                slip.getVehicleNo(),
                                slip.getSlipNo(),
                                slip.getDriverName(),
                                slip.getNotes()
                        )
                );
                slip.setSalesInvoiceId(invoiceId);
                creditSlipRepository.save(slip);
            }
        }

        shift.closeAndPost(request.cashCollected(), request.digitalCollected(), request.notes());
        List<FuelCreditInvoicePort.WalkInFuelLine> walkInLines = buildWalkInFuelLines(readings, slips, nozzleMap);
        FuelCreditInvoicePort.WalkInFuelInvoiceSummary walkInSummary = null;
        if (!walkInLines.isEmpty()) {
            walkInSummary = creditInvoicePort.createWalkInFuelSalesInvoiceSummary(
                    tenantId,
                    companyId,
                    new FuelCreditInvoicePort.WalkInFuelSalesCommand(
                            shift.getBranchId(),
                            fiscalYearId,
                            shift.getShiftDate(),
                            shift.getShiftNumber(),
                            shift.getTotalCashCollected(),
                            shift.getTotalDigitalCollected(),
                            walkInLines,
                            shift.getNotes()
                    )
            );
        }

        // Mark walk-in invoicing as reconciled (even if zero walk-in sales)
        // so retroactive reconciliation skips this shift.
        shift.setWalkInInvoiced(true);
        FuelMeterShift savedShift = shiftRepository.save(shift);

        BigDecimal cashCollected = savedShift.getTotalCashCollected();
        BigDecimal digitalCollected = savedShift.getTotalDigitalCollected();
        BigDecimal cashAndDigitalTotal = cashCollected.add(digitalCollected).setScale(2, RoundingMode.HALF_UP);
        if (cashAndDigitalTotal.signum() > 0) {
            BigDecimal eventTaxable = BigDecimal.ZERO;
            BigDecimal eventNonTaxable = cashAndDigitalTotal;
            BigDecimal eventVat = BigDecimal.ZERO;
            if (walkInSummary != null && walkInSummary.vatAmount() != null && walkInSummary.vatAmount().signum() > 0
                    && walkInSummary.totalAmount() != null && walkInSummary.totalAmount().signum() > 0) {
                if (walkInSummary.totalAmount().setScale(2, RoundingMode.HALF_UP).compareTo(cashAndDigitalTotal) == 0) {
                    eventVat = walkInSummary.vatAmount().setScale(2, RoundingMode.HALF_UP);
                    eventNonTaxable = walkInSummary.nonTaxableAmount() != null
                            ? walkInSummary.nonTaxableAmount().setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
                    eventTaxable = cashAndDigitalTotal.subtract(eventVat).subtract(eventNonTaxable).setScale(2, RoundingMode.HALF_UP);
                } else {
                    BigDecimal vatShare = walkInSummary.vatAmount().divide(walkInSummary.totalAmount(), 8, RoundingMode.HALF_UP);
                    BigDecimal nonTaxShare = walkInSummary.nonTaxableAmount() != null
                            ? walkInSummary.nonTaxableAmount().divide(walkInSummary.totalAmount(), 8, RoundingMode.HALF_UP)
                            : BigDecimal.ZERO;
                    eventVat = cashAndDigitalTotal.multiply(vatShare).setScale(2, RoundingMode.HALF_UP);
                    eventNonTaxable = cashAndDigitalTotal.multiply(nonTaxShare).setScale(2, RoundingMode.HALF_UP);
                    eventTaxable = cashAndDigitalTotal.subtract(eventVat).subtract(eventNonTaxable).setScale(2, RoundingMode.HALF_UP);
                }
            }
            eventPublisher.publishEvent(new PosSaleCompletedEvent(
                    tenantId,
                    companyId,
                    savedShift.getBranchId(),
                    savedShift.getFiscalYearId(),
                    savedShift.getId(),
                    savedShift.getShiftNumber(),
                    null,
                    "Fuel Walk-in Sales",
                    null,
                    "SPLIT",
                    eventTaxable.add(eventNonTaxable),
                    BigDecimal.ZERO,
                    eventTaxable,
                    eventNonTaxable,
                    eventVat,
                    cashAndDigitalTotal,
                    cashAndDigitalTotal,
                    BigDecimal.ZERO,
                    cashCollected.setScale(2, RoundingMode.HALF_UP),
                    digitalCollected.setScale(2, RoundingMode.HALF_UP),
                    savedShift.getShiftDate(),
                    Instant.now(),
                    resolveActorName(),
                    List.of()
            ));
        }

        if (totalCogsCost.signum() > 0) {
            eventPublisher.publishEvent(new PosRecipeCogsPostedEvent(
                    tenantId,
                    companyId,
                    savedShift.getBranchId(),
                    fiscalYearId,
                    savedShift.getId(),
                    savedShift.getShiftNumber(),
                    savedShift.getShiftDate(),
                    totalCogsCost.setScale(2, RoundingMode.HALF_UP)
            ));
        }

        return loadFullResponse(tenantId, companyId, savedShift);
    }

    private void applyReadings(
            Long tenantId,
            Long companyId,
            FuelMeterShift shift,
            List<SaveNozzleReadingRequest> readingRequests
    ) {
        if (readingRequests == null || readingRequests.isEmpty()) {
            return;
        }
        for (SaveNozzleReadingRequest req : readingRequests) {
            FuelNozzle nozzle = nozzleRepository.findByIdAndTenantIdAndCompanyId(req.nozzleId(), tenantId, companyId)
                    .orElseThrow(() -> new EntityNotFoundException("Fuel nozzle not found: " + req.nozzleId()));
            if (!nozzle.getBranchId().equals(shift.getBranchId())) {
                throw new IllegalArgumentException("Nozzle " + nozzle.getCode() + " does not belong to shift branch");
            }
            FuelNozzleShiftReading reading = readingRepository
                    .findByTenantIdAndCompanyIdAndShiftIdAndNozzleId(tenantId, companyId, shift.getId(), nozzle.getId())
                    .orElseGet(() -> FuelNozzleShiftReading.initializeForShift(
                            tenantId,
                            companyId,
                            shift.getBranchId(),
                            shift.getId(),
                            nozzle.getId(),
                            nozzle.getCurrentMeterReading(),
                            nozzle.getUnitPrice()
                    ));
            BigDecimal effectiveUnitPrice = req.unitPrice() != null ? req.unitPrice() : nozzle.getUnitPrice();
            reading.recordReading(req.closingMeter(), req.testingLiters(), effectiveUnitPrice);
            readingRepository.save(reading);
        }
    }

    private void recomputeAndSaveShiftTotals(Long tenantId, Long companyId, FuelMeterShift shift) {
        List<FuelNozzleShiftReading> readings = readingRepository
                .findByTenantIdAndCompanyIdAndShiftIdOrderByIdAsc(tenantId, companyId, shift.getId());
        List<FuelCreditSlip> slips = creditSlipRepository
                .findByTenantIdAndCompanyIdAndShiftIdOrderByIdAsc(tenantId, companyId, shift.getId());

        BigDecimal gross = BigDecimal.ZERO;
        BigDecimal testing = BigDecimal.ZERO;
        BigDecimal net = BigDecimal.ZERO;
        BigDecimal sales = BigDecimal.ZERO;
        for (FuelNozzleShiftReading r : readings) {
            gross = gross.add(r.getGrossLiters() != null ? r.getGrossLiters() : BigDecimal.ZERO);
            testing = testing.add(r.getTestingLiters() != null ? r.getTestingLiters() : BigDecimal.ZERO);
            net = net.add(r.getNetBillableLiters() != null ? r.getNetBillableLiters() : BigDecimal.ZERO);
            sales = sales.add(r.getSalesAmount() != null ? r.getSalesAmount() : BigDecimal.ZERO);
        }

        BigDecimal creditTotal = slips.stream()
                .map(s -> s.getAmount() != null ? s.getAmount() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        shift.updateMeterAndCreditTotals(gross, testing, net, sales, creditTotal);
        shiftRepository.save(shift);
    }

    private FuelMeterShiftResponse loadFullResponse(Long tenantId, Long companyId, FuelMeterShift shift) {
        String branchName = branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, shift.getBranchId())
                .map(Branch::getBranchName)
                .orElse(null);
        List<FuelNozzleShiftReading> readings = readingRepository
                .findByTenantIdAndCompanyIdAndShiftIdOrderByIdAsc(tenantId, companyId, shift.getId());
        List<FuelCreditSlip> slips = creditSlipRepository
                .findByTenantIdAndCompanyIdAndShiftIdOrderByIdAsc(tenantId, companyId, shift.getId());
        Map<Long, FuelNozzle> nozzleMap = nozzleRepository.findAllScoped(tenantId, companyId, shift.getBranchId()).stream()
                .collect(Collectors.toMap(FuelNozzle::getId, n -> n));
        Map<Long, FuelTank> tankMap = tankRepository.findAllScoped(tenantId, companyId, shift.getBranchId()).stream()
                .collect(Collectors.toMap(FuelTank::getId, t -> t));

        return toResponse(shift, branchName, readings, slips, nozzleMap, tankMap);
    }

    private FuelMeterShiftResponse toResponse(
            FuelMeterShift shift,
            String branchName,
            List<FuelNozzleShiftReading> readings,
            List<FuelCreditSlip> slips,
            Map<Long, FuelNozzle> nozzleMap,
            Map<Long, FuelTank> tankMap
    ) {
        List<FuelNozzleReadingResponse> readingDtos = readings.stream()
                .map(r -> {
                    FuelNozzle nozzle = nozzleMap.get(r.getNozzleId());
                    FuelTank tank = nozzle != null ? tankMap.get(nozzle.getTankId()) : null;
                    Long fuelItemId = nozzle != null ? nozzle.getFuelItemId() : (tank != null ? tank.getFuelItemId() : null);
                    ItemService.ItemResponse item = fuelItemId != null ? itemService.findById(fuelItemId).orElse(null) : null;
                    return new FuelNozzleReadingResponse(
                            r.getId(),
                            r.getNozzleId(),
                            nozzle != null ? nozzle.getCode() : null,
                            nozzle != null ? nozzle.getName() : null,
                            nozzle != null ? nozzle.getDispenserName() : null,
                            tank != null ? tank.getId() : null,
                            tank != null ? tank.getCode() : null,
                            fuelItemId,
                            item != null ? item.getName() : null,
                            r.getOpeningMeter(),
                            r.getClosingMeter(),
                            r.getGrossLiters(),
                            r.getTestingLiters(),
                            r.getNetBillableLiters(),
                            r.getUnitPrice(),
                            r.getSalesAmount()
                    );
                })
                .toList();

        List<FuelCreditSlipResponse> slipDtos = slips.stream()
                .map(s -> {
                    ItemService.ItemResponse item = itemService.findById(s.getFuelItemId()).orElse(null);
                    return new FuelCreditSlipResponse(
                            s.getId(),
                            s.getFiscalYearId(),
                            s.getShiftId(),
                            s.getSlipNo(),
                            s.getCustomerId(),
                            s.getVehicleNo(),
                            s.getDriverName(),
                            s.getFuelItemId(),
                            item != null ? item.getName() : null,
                            s.getLiters(),
                            s.getUnitPrice(),
                            s.getAmount(),
                            s.getSalesInvoiceId(),
                            s.getNotes()
                    );
                })
                .toList();

        return new FuelMeterShiftResponse(
                shift.getId(),
                shift.getBranchId(),
                shift.getFiscalYearId(),
                branchName,
                shift.getShiftNumber(),
                shift.getShiftDate(),
                shift.getShiftName(),
                shift.getAttendantName(),
                shift.getCashierUserId(),
                shift.getStatus(),
                shift.getTotalGrossLiters(),
                shift.getTotalTestingLiters(),
                shift.getTotalNetLiters(),
                shift.getTotalSalesAmount(),
                shift.getTotalCashCollected(),
                shift.getTotalDigitalCollected(),
                shift.getTotalCreditAmount(),
                shift.getCashShortOver(),
                shift.getNotes(),
                shift.getClosedAt(),
                readingDtos,
                slipDtos
        );
    }

    private Long resolveUserIdLong() {
        String raw = businessContext.getUserId();
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String resolveActorName() {
        String fullName = businessContext.getCurrentUserFullName();
        if (fullName != null && !fullName.isBlank()) {
            return fullName.trim();
        }
        String userId = businessContext.getUserId();
        return (userId != null && !userId.isBlank()) ? userId : "system";
    }

    private List<FuelCreditInvoicePort.WalkInFuelLine> buildWalkInFuelLines(
            List<FuelNozzleShiftReading> readings,
            List<FuelCreditSlip> slips,
            Map<Long, FuelNozzle> nozzleMap
    ) {
        Map<Long, BigDecimal> walkInLitersByFuelItem = new LinkedHashMap<>();
        Map<Long, BigDecimal> walkInAmountByFuelItem = new LinkedHashMap<>();
        Map<Long, BigDecimal> unitPriceByFuelItem = new LinkedHashMap<>();

        for (FuelNozzleShiftReading reading : readings) {
            if (reading.getNetBillableLiters() == null || reading.getNetBillableLiters().signum() <= 0) {
                continue;
            }
            FuelNozzle nozzle = nozzleMap.get(reading.getNozzleId());
            if (nozzle == null || nozzle.getFuelItemId() == null) {
                continue;
            }
            Long fuelItemId = nozzle.getFuelItemId();
            walkInLitersByFuelItem.merge(fuelItemId, reading.getNetBillableLiters(), BigDecimal::add);
            walkInAmountByFuelItem.merge(fuelItemId,
                    reading.getSalesAmount() != null ? reading.getSalesAmount() : BigDecimal.ZERO,
                    BigDecimal::add);
            unitPriceByFuelItem.merge(fuelItemId,
                    reading.getUnitPrice() != null ? reading.getUnitPrice() : BigDecimal.ZERO,
                    (existing, latest) -> latest);
        }

        for (FuelCreditSlip slip : slips) {
            if (slip.getFuelItemId() == null) {
                continue;
            }
            Long fuelItemId = slip.getFuelItemId();
            walkInLitersByFuelItem.merge(fuelItemId,
                    slip.getLiters() != null ? slip.getLiters().negate() : BigDecimal.ZERO,
                    BigDecimal::add);
            walkInAmountByFuelItem.merge(fuelItemId,
                    slip.getAmount() != null ? slip.getAmount().negate() : BigDecimal.ZERO,
                    BigDecimal::add);
        }

        List<FuelCreditInvoicePort.WalkInFuelLine> lines = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> entry : walkInLitersByFuelItem.entrySet()) {
            Long fuelItemId = entry.getKey();
            BigDecimal walkInLiters = entry.getValue();
            BigDecimal walkInAmount = walkInAmountByFuelItem.getOrDefault(fuelItemId, BigDecimal.ZERO);
            if (walkInLiters.signum() > 0 && walkInAmount.signum() > 0) {
                BigDecimal unitPrice = unitPriceByFuelItem.getOrDefault(fuelItemId, BigDecimal.ZERO);
                lines.add(new FuelCreditInvoicePort.WalkInFuelLine(fuelItemId, walkInLiters, unitPrice, walkInAmount));
            }
        }
        return lines;
    }

    /**
     * Retroactively creates sales invoices for credit slips and walk-in fuel sales on all posted
     * shifts in the active tenant/company that have not yet been reconciled (walkInInvoiced = false).
     */
    public int reconcileWalkInInvoices() {
        Long tenantId = businessContext.getTenantId();
        Long companyId = businessContext.getCompanyId();
        List<FuelMeterShift> unreconciled = shiftRepository
                .findByTenantIdAndCompanyIdAndStatusAndWalkInInvoicedFalse(
                        tenantId, companyId, FuelShiftStatus.POSTED);
        return reconcileShiftList(unreconciled);
    }

    /**
     * On application startup, retroactively creates sales invoices for posted shifts across
     * all tenants/companies that were closed before walk-in invoice creation was deployed.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        try {
            List<FuelMeterShift> unreconciled = shiftRepository.findByStatusAndWalkInInvoicedFalse(FuelShiftStatus.POSTED);
            if (!unreconciled.isEmpty()) {
                int reconciledCount = reconcileShiftList(unreconciled);
                org.slf4j.LoggerFactory.getLogger(FuelMeterShiftService.class)
                        .info("Startup reconciliation invoiced {} fuel meter shift(s).", reconciledCount);
            }
        } catch (Exception ex) {
            org.slf4j.LoggerFactory.getLogger(FuelMeterShiftService.class)
                    .warn("Startup reconciliation of walk-in fuel invoices skipped: {}", ex.getMessage());
        }
    }

    private int reconcileShiftList(List<FuelMeterShift> unreconciled) {
        if (unreconciled == null || unreconciled.isEmpty()) {
            return 0;
        }
        int processed = 0;
        for (FuelMeterShift candidate : unreconciled) {
            try {
                boolean ok;
                if (transactionManager != null) {
                    TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
                    txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                    ok = Boolean.TRUE.equals(txTemplate.execute(status -> reconcileSingleShift(candidate.getId())));
                } else {
                    ok = reconcileSingleShift(candidate.getId());
                }
                if (ok) {
                    processed++;
                }
            } catch (Exception ex) {
                org.slf4j.LoggerFactory.getLogger(FuelMeterShiftService.class)
                        .warn("Failed to reconcile invoices for fuel shift {}: {}",
                                candidate.getShiftNumber(), ex.getMessage());
            }
        }
        return processed;
    }

    private boolean reconcileSingleShift(Long shiftId) {
        FuelMeterShift shift = shiftRepository.findById(shiftId).orElse(null);
        if (shift == null || shift.getStatus() != FuelShiftStatus.POSTED || Boolean.TRUE.equals(shift.getWalkInInvoiced())) {
            return false;
        }
        Long tenantId = shift.getTenantId();
        Long companyId = shift.getCompanyId();
        Long branchId = shift.getBranchId();
        Long fiscalYearId = shift.getFiscalYearId();

        Authentication prevAuth = SecurityContextHolder.getContext().getAuthentication();
        String prevTenant = TenantContext.getTenantId();
        String prevReqTenant = RequestContext.getTenantId();
        String prevReqCompany = RequestContext.getCompanyId();
        String prevReqFy = RequestContext.getFiscalYearId();
        String prevReqUser = RequestContext.getUserId();
        BranchContext.BranchScope prevBranch = BranchContext.getScope();
        FiscalYearContext.FiscalYearSnapshot prevFySnapshot = FiscalYearContext.getSnapshot();

        try {
            JwtAuthenticatedUser systemPrincipal = new JwtAuthenticatedUser(
                    "0", "system-fuel-reconcile", "system@erp.local",
                    "Fuel Shift Reconciliation", tenantId,
                    List.of("TENANT_ADMIN"),
                    List.of("SALES_INVOICE_CREATE", "SALES_INVOICE_VIEW"));
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    systemPrincipal, null, List.of(new SimpleGrantedAuthority("ROLE_TENANT_ADMIN"))));
            TenantContext.setTenantId(String.valueOf(tenantId));
            RequestContext.setTenantId(String.valueOf(tenantId));
            RequestContext.setCompanyId(String.valueOf(companyId));
            RequestContext.setUserId("0");
            if (fiscalYearId != null) {
                RequestContext.setFiscalYearId(String.valueOf(fiscalYearId));
                if (fiscalYearContextResolver != null) {
                    FiscalYearContext.setSnapshot(
                            fiscalYearContextResolver.loadSnapshot(tenantId, companyId, fiscalYearId));
                }
            }
            if (branchId != null) {
                BranchContext.setScope(new BranchContext.BranchScope(branchId, java.util.Set.of(branchId), true));
            }

            List<FuelNozzleShiftReading> readings = readingRepository
                    .findByTenantIdAndCompanyIdAndShiftIdOrderByIdAsc(tenantId, companyId, shift.getId());
            List<FuelCreditSlip> slips = creditSlipRepository
                    .findByTenantIdAndCompanyIdAndShiftIdOrderByIdAsc(tenantId, companyId, shift.getId());

            for (FuelCreditSlip slip : slips) {
                if (slip.getSalesInvoiceId() == null) {
                    Long invoiceId = creditInvoicePort.createCreditSlipInvoice(
                            tenantId,
                            companyId,
                            new FuelCreditInvoicePort.CreditSlipInvoiceCommand(
                                    slip.getCustomerId(),
                                    branchId,
                                    fiscalYearId,
                                    shift.getShiftDate(),
                                    slip.getFuelItemId(),
                                    slip.getLiters(),
                                    slip.getUnitPrice(),
                                    slip.getVehicleNo(),
                                    slip.getSlipNo(),
                                    slip.getDriverName(),
                                    slip.getNotes()
                            )
                    );
                    slip.setSalesInvoiceId(invoiceId);
                    creditSlipRepository.save(slip);
                }
            }

            Map<Long, FuelNozzle> nozzleMap = nozzleRepository
                    .findAllScoped(tenantId, companyId, branchId).stream()
                    .collect(Collectors.toMap(FuelNozzle::getId, n -> n));

            List<FuelCreditInvoicePort.WalkInFuelLine> walkInLines = buildWalkInFuelLines(readings, slips, nozzleMap);
            if (!walkInLines.isEmpty()) {
                creditInvoicePort.createWalkInFuelSalesInvoiceSummary(
                        tenantId,
                        companyId,
                        new FuelCreditInvoicePort.WalkInFuelSalesCommand(
                                branchId,
                                fiscalYearId,
                                shift.getShiftDate(),
                                shift.getShiftNumber(),
                                shift.getTotalCashCollected(),
                                shift.getTotalDigitalCollected(),
                                walkInLines,
                                shift.getNotes()
                        )
                );
            }

            shift.setWalkInInvoiced(true);
            shiftRepository.save(shift);
            return true;
        } finally {
            if (prevAuth != null) {
                SecurityContextHolder.getContext().setAuthentication(prevAuth);
            } else {
                SecurityContextHolder.clearContext();
            }
            if (prevTenant != null) TenantContext.setTenantId(prevTenant); else TenantContext.clear();
            RequestContext.clear();
            if (prevReqTenant != null) RequestContext.setTenantId(prevReqTenant);
            if (prevReqCompany != null) RequestContext.setCompanyId(prevReqCompany);
            if (prevReqFy != null) RequestContext.setFiscalYearId(prevReqFy);
            if (prevReqUser != null) RequestContext.setUserId(prevReqUser);
            if (prevBranch != null) BranchContext.setScope(prevBranch); else BranchContext.clear();
            if (prevFySnapshot != null) FiscalYearContext.setSnapshot(prevFySnapshot); else FiscalYearContext.clear();
        }
    }

    private record WarehouseItemKey(Long warehouseId, Long fuelItemId) {}
}

