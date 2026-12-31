package com.erp.business.hr.infrastructure.web;

import com.erp.business.hr.application.model.PayrollConfigModels.PayrollComponentDto;
import com.erp.business.hr.application.model.PayrollConfigModels.PayrollConfigDto;
import com.erp.business.hr.application.model.PayrollConfigModels.PayrollTaxSlabDto;
import com.erp.business.hr.application.model.PayrollConfigModels.ReplaceTaxSlabsRequest;
import com.erp.business.hr.application.model.PayrollConfigModels.SalaryStructureDto;
import com.erp.business.hr.application.model.PayrollConfigModels.SavePayrollComponentRequest;
import com.erp.business.hr.application.model.PayrollConfigModels.SaveSalaryStructureRequest;
import com.erp.business.hr.application.model.PayrollConfigModels.UpsertPayrollConfigRequest;
import com.erp.business.hr.application.service.PayrollConfigService;
import com.erp.platform.security.annotation.RequiresModule;
import com.erp.platform.security.annotation.RequiresPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.erp.business.hr.interfaces.security.HrPermissions.HR_CONFIG_UPDATE;
import static com.erp.business.hr.interfaces.security.HrPermissions.HR_VIEW;
import static com.erp.business.hr.interfaces.security.HrPermissions.MODULE_HR;

@RestController
@RequestMapping("/api/v1/hr")
@RequiredArgsConstructor
@RequiresModule(MODULE_HR)
public class HrConfigController {

    private final PayrollConfigService configService;

    @GetMapping("/config")
    @RequiresPermission(HR_VIEW)
    public ResponseEntity<PayrollConfigDto> getConfig(@RequestParam(name = "branchId", required = false) Long branchId) {
        return ResponseEntity.ok(configService.getConfig(branchId));
    }

    @PutMapping("/config")
    @RequiresPermission(HR_CONFIG_UPDATE)
    public ResponseEntity<PayrollConfigDto> upsertConfig(@Valid @RequestBody UpsertPayrollConfigRequest request) {
        return ResponseEntity.ok(configService.upsertConfig(request));
    }

    @GetMapping("/components")
    @RequiresPermission(HR_VIEW)
    public ResponseEntity<List<PayrollComponentDto>> listComponents() {
        return ResponseEntity.ok(configService.listComponents());
    }

    @PostMapping("/components")
    @RequiresPermission(HR_CONFIG_UPDATE)
    public ResponseEntity<PayrollComponentDto> createComponent(@Valid @RequestBody SavePayrollComponentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(configService.createComponent(request));
    }

    @PutMapping("/components/{id:\\d+}")
    @RequiresPermission(HR_CONFIG_UPDATE)
    public ResponseEntity<PayrollComponentDto> updateComponent(
            @PathVariable("id") Long id,
            @Valid @RequestBody SavePayrollComponentRequest request
    ) {
        return ResponseEntity.ok(configService.updateComponent(id, request));
    }

    @GetMapping("/structures")
    @RequiresPermission(HR_VIEW)
    public ResponseEntity<List<SalaryStructureDto>> listStructures() {
        return ResponseEntity.ok(configService.listStructures());
    }

    @PostMapping("/structures")
    @RequiresPermission(HR_CONFIG_UPDATE)
    public ResponseEntity<SalaryStructureDto> createStructure(@Valid @RequestBody SaveSalaryStructureRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(configService.createStructure(request));
    }

    @PutMapping("/structures/{id:\\d+}")
    @RequiresPermission(HR_CONFIG_UPDATE)
    public ResponseEntity<SalaryStructureDto> updateStructure(
            @PathVariable("id") Long id,
            @Valid @RequestBody SaveSalaryStructureRequest request
    ) {
        return ResponseEntity.ok(configService.updateStructure(id, request));
    }

    @GetMapping("/tax-slabs")
    @RequiresPermission(HR_VIEW)
    public ResponseEntity<List<PayrollTaxSlabDto>> listTaxSlabs(
            @RequestParam(name = "fiscalYearLabel", required = false) String fiscalYearLabel,
            @RequestParam(name = "maritalStatus", required = false) String maritalStatus
    ) {
        return ResponseEntity.ok(configService.listTaxSlabs(fiscalYearLabel, maritalStatus));
    }

    @PutMapping("/tax-slabs")
    @RequiresPermission(HR_CONFIG_UPDATE)
    public ResponseEntity<List<PayrollTaxSlabDto>> replaceTaxSlabs(
            @Valid @RequestBody ReplaceTaxSlabsRequest request
    ) {
        return ResponseEntity.ok(configService.replaceTaxSlabs(request));
    }
}
