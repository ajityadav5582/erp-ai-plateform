package com.erp.business.fuel.interfaces.rest;

import com.erp.business.fuel.application.FuelMeterShiftService;
import com.erp.business.fuel.application.FuelNozzleService;
import com.erp.business.fuel.application.FuelReportService;
import com.erp.business.fuel.application.FuelTankAndDipService;
import com.erp.business.fuel.domain.FuelShiftStatus;
import com.erp.business.fuel.dto.FuelDtos.BatchNozzleReadingsRequest;
import com.erp.business.fuel.dto.FuelDtos.CloseFuelShiftRequest;
import com.erp.business.fuel.dto.FuelDtos.AttendantCashVarianceReportResponse;
import com.erp.business.fuel.dto.FuelDtos.FuelCreditSlipStatementResponse;
import com.erp.business.fuel.dto.FuelDtos.FuelDsrRowResponse;
import com.erp.business.fuel.dto.FuelDtos.FuelMeterShiftResponse;
import com.erp.business.fuel.dto.FuelDtos.FuelNozzleResponse;
import com.erp.business.fuel.dto.FuelDtos.FuelSalesMarginResponse;
import com.erp.business.fuel.dto.FuelDtos.FuelTankDipResponse;
import com.erp.business.fuel.dto.FuelDtos.FuelTankResponse;
import com.erp.business.fuel.dto.FuelDtos.OpenFuelShiftRequest;
import com.erp.business.fuel.dto.FuelDtos.RecordFuelCreditSlipRequest;
import com.erp.business.fuel.dto.FuelDtos.RecordFuelTankDipRequest;
import com.erp.business.fuel.dto.FuelDtos.SaveFuelNozzleRequest;
import com.erp.business.fuel.dto.FuelDtos.SaveFuelTankRequest;
import com.erp.business.fuel.dto.FuelDtos.SaveNozzleReadingRequest;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/fuel")
@RequiredArgsConstructor
@RequiresModule({"INVENTORY", "POS"})
public class FuelController {

    private final FuelTankAndDipService tankAndDipService;
    private final FuelNozzleService nozzleService;
    private final FuelMeterShiftService shiftService;
    private final FuelReportService reportService;

    @GetMapping("/tanks")
    @RequiresPermission("INVENTORY_VIEW")
    public ResponseEntity<List<FuelTankResponse>> listTanks(
            @RequestParam(value = "branchId", required = false) Long branchId,
            @RequestParam(value = "includeAllBranches", defaultValue = "false") boolean includeAllBranches
    ) {
        return ResponseEntity.ok(tankAndDipService.listTanks(branchId, includeAllBranches));
    }

    @PostMapping("/tanks")
    @RequiresPermission("INVENTORY_ADJUST")
    public ResponseEntity<FuelTankResponse> createTank(@Valid @RequestBody SaveFuelTankRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tankAndDipService.createTank(request));
    }

    @PutMapping("/tanks/{id}")
    @RequiresPermission("INVENTORY_ADJUST")
    public ResponseEntity<FuelTankResponse> updateTank(
            @PathVariable Long id,
            @Valid @RequestBody SaveFuelTankRequest request
    ) {
        return ResponseEntity.ok(tankAndDipService.updateTank(id, request));
    }

    @GetMapping("/tank-dips")
    @RequiresPermission("INVENTORY_VIEW")
    public ResponseEntity<List<FuelTankDipResponse>> listTankDips(
            @RequestParam(value = "tankId", required = false) Long tankId,
            @RequestParam(value = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(value = "branchId", required = false) Long branchId,
            @RequestParam(value = "includeAllBranches", defaultValue = "false") boolean includeAllBranches
    ) {
        return ResponseEntity.ok(tankAndDipService.listTankDips(tankId, branchId, includeAllBranches, fiscalYearId));
    }

    @PostMapping("/tank-dips")
    @RequiresPermission("INVENTORY_ADJUST")
    public ResponseEntity<FuelTankDipResponse> recordTankDip(
            @Valid @RequestBody RecordFuelTankDipRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tankAndDipService.recordTankDip(request));
    }

    @PostMapping("/tank-dips/{id}/post")
    @RequiresPermission("INVENTORY_ADJUST")
    public ResponseEntity<FuelTankDipResponse> postTankDipAdjustment(@PathVariable Long id) {
        return ResponseEntity.ok(tankAndDipService.postTankDipAdjustment(id));
    }

    @GetMapping("/nozzles")
    @RequiresPermission("INVENTORY_VIEW")
    public ResponseEntity<List<FuelNozzleResponse>> listNozzles(
            @RequestParam(value = "branchId", required = false) Long branchId,
            @RequestParam(value = "includeAllBranches", defaultValue = "false") boolean includeAllBranches
    ) {
        return ResponseEntity.ok(nozzleService.listNozzles(branchId, includeAllBranches));
    }

    @PostMapping("/nozzles")
    @RequiresPermission("INVENTORY_ADJUST")
    public ResponseEntity<FuelNozzleResponse> createNozzle(@Valid @RequestBody SaveFuelNozzleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(nozzleService.createNozzle(request));
    }

    @PutMapping("/nozzles/{id}")
    @RequiresPermission("INVENTORY_ADJUST")
    public ResponseEntity<FuelNozzleResponse> updateNozzle(
            @PathVariable Long id,
            @Valid @RequestBody SaveFuelNozzleRequest request
    ) {
        return ResponseEntity.ok(nozzleService.updateNozzle(id, request));
    }

    @GetMapping("/shifts")
    @RequiresPermission("POS_SESSION_VIEW")
    public ResponseEntity<List<FuelMeterShiftResponse>> listShifts(
            @RequestParam(value = "branchId", required = false) Long branchId,
            @RequestParam(value = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(value = "includeAllBranches", defaultValue = "false") boolean includeAllBranches,
            @RequestParam(value = "status", required = false) FuelShiftStatus status
    ) {
        return ResponseEntity.ok(shiftService.listShifts(branchId, includeAllBranches, status, fiscalYearId));
    }

    @GetMapping("/shifts/{id}")
    @RequiresPermission("POS_SESSION_VIEW")
    public ResponseEntity<FuelMeterShiftResponse> getShift(@PathVariable Long id) {
        return ResponseEntity.ok(shiftService.getShift(id));
    }

    @PostMapping("/shifts")
    @RequiresPermission("POS_SESSION_OPEN")
    public ResponseEntity<FuelMeterShiftResponse> openShift(@Valid @RequestBody OpenFuelShiftRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(shiftService.openShift(request));
    }

    @PostMapping("/shifts/{id}/readings")
    @RequiresPermission("POS_SESSION_OPEN")
    public ResponseEntity<FuelMeterShiftResponse> saveReadings(
            @PathVariable Long id,
            @Valid @RequestBody BatchNozzleReadingsRequest request
    ) {
        List<SaveNozzleReadingRequest> list = request.readings();
        return ResponseEntity.ok(shiftService.saveReadings(id, list));
    }

    @PostMapping("/shifts/{id}/credit-slips")
    @RequiresPermission("POS_SESSION_OPEN")
    public ResponseEntity<FuelMeterShiftResponse> addCreditSlip(
            @PathVariable Long id,
            @Valid @RequestBody RecordFuelCreditSlipRequest request
    ) {
        return ResponseEntity.ok(shiftService.addCreditSlip(id, request));
    }

    @DeleteMapping("/shifts/{id}/credit-slips/{slipId}")
    @RequiresPermission("POS_SESSION_OPEN")
    public ResponseEntity<FuelMeterShiftResponse> deleteCreditSlip(
            @PathVariable Long id,
            @PathVariable Long slipId
    ) {
        return ResponseEntity.ok(shiftService.deleteCreditSlip(id, slipId));
    }

    @PostMapping("/shifts/{id}/close")
    @RequiresPermission("POS_SESSION_CLOSE")
    public ResponseEntity<FuelMeterShiftResponse> closeShift(
            @PathVariable Long id,
            @Valid @RequestBody CloseFuelShiftRequest request
    ) {
        return ResponseEntity.ok(shiftService.closeShift(id, request));
    }

    @PostMapping("/shifts/reconcile-invoices")
    @RequiresPermission("POS_SESSION_CLOSE")
    public ResponseEntity<java.util.Map<String, Integer>> reconcileInvoices() {
        int count = shiftService.reconcileWalkInInvoices();
        return ResponseEntity.ok(java.util.Map.of("reconciledShifts", count));
    }

    @GetMapping("/reports/dsr")
    @RequiresPermission("INVENTORY_VIEW")
    public ResponseEntity<List<FuelDsrRowResponse>> getDailyStockRegister(
            @RequestParam(value = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(value = "tankId", required = false) Long tankId,
            @RequestParam(value = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(value = "branchId", required = false) Long branchId,
            @RequestParam(value = "includeAllBranches", defaultValue = "false") boolean includeAllBranches
    ) {
        return ResponseEntity.ok(
                reportService.getDailyStockRegister(fromDate, toDate, tankId, fiscalYearId, branchId, includeAllBranches));
    }

    @GetMapping("/reports/credit-slips")
    @RequiresPermission("INVENTORY_VIEW")
    public ResponseEntity<FuelCreditSlipStatementResponse> getCreditSlipStatement(
            @RequestParam(value = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(value = "customerId", required = false) Long customerId,
            @RequestParam(value = "vehicleNo", required = false) String vehicleNo,
            @RequestParam(value = "fuelItemId", required = false) Long fuelItemId,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(value = "branchId", required = false) Long branchId,
            @RequestParam(value = "includeAllBranches", defaultValue = "false") boolean includeAllBranches
    ) {
        return ResponseEntity.ok(
                reportService.getCreditSlipStatement(
                        fromDate, toDate, customerId, vehicleNo, fuelItemId, status, fiscalYearId, branchId, includeAllBranches));
    }

    @GetMapping("/reports/fuel-sales-margin")
    @RequiresPermission("INVENTORY_VIEW")
    public ResponseEntity<FuelSalesMarginResponse> getFuelSalesMargin(
            @RequestParam(value = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(value = "fuelItemId", required = false) Long fuelItemId,
            @RequestParam(value = "tankId", required = false) Long tankId,
            @RequestParam(value = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(value = "branchId", required = false) Long branchId,
            @RequestParam(value = "includeAllBranches", defaultValue = "false") boolean includeAllBranches
    ) {
        return ResponseEntity.ok(
                reportService.getFuelSalesMargin(
                        fromDate, toDate, fuelItemId, tankId, fiscalYearId, branchId, includeAllBranches));
    }

    @GetMapping("/reports/attendant-cash-variance")
    @RequiresPermission("INVENTORY_VIEW")
    public ResponseEntity<AttendantCashVarianceReportResponse> getAttendantCashVarianceReport(
            @RequestParam(value = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(value = "attendantId", required = false) Long attendantId,
            @RequestParam(value = "fiscalYearId", required = false) Long fiscalYearId,
            @RequestParam(value = "branchId", required = false) Long branchId,
            @RequestParam(value = "includeAllBranches", defaultValue = "false") boolean includeAllBranches
    ) {
        return ResponseEntity.ok(reportService.getAttendantCashVarianceReport(
                fromDate, toDate, attendantId, fiscalYearId, branchId, includeAllBranches));
    }
}
