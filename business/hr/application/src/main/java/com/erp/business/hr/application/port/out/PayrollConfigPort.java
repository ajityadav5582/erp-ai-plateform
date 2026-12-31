package com.erp.business.hr.application.port.out;

import com.erp.business.hr.application.model.PayrollConfigModels.PayrollComponentDto;
import com.erp.business.hr.application.model.PayrollConfigModels.PayrollConfigDto;
import com.erp.business.hr.application.model.PayrollConfigModels.PayrollTaxSlabDto;
import com.erp.business.hr.application.model.PayrollConfigModels.ReplaceTaxSlabsRequest;
import com.erp.business.hr.application.model.PayrollConfigModels.SalaryStructureDto;
import com.erp.business.hr.application.model.PayrollConfigModels.SavePayrollComponentRequest;
import com.erp.business.hr.application.model.PayrollConfigModels.SaveSalaryStructureRequest;
import com.erp.business.hr.application.model.PayrollConfigModels.UpsertPayrollConfigRequest;

import java.util.List;
import java.util.Optional;

public interface PayrollConfigPort {

    Optional<PayrollConfigDto> findConfigForBranch(Long tenantId, Long companyId, Long branchId);

    Optional<PayrollConfigDto> findCompanyDefaultConfig(Long tenantId, Long companyId);

    PayrollConfigDto saveConfig(Long tenantId, Long companyId, UpsertPayrollConfigRequest request);

    List<PayrollComponentDto> listComponents(Long tenantId, Long companyId);

    Optional<PayrollComponentDto> findComponentById(Long tenantId, Long companyId, Long componentId);

    boolean existsComponentByCode(Long tenantId, Long companyId, String code);

    PayrollComponentDto saveComponent(Long tenantId, Long companyId, Long existingId, SavePayrollComponentRequest request);

    List<SalaryStructureDto> listStructures(Long tenantId, Long companyId);

    Optional<SalaryStructureDto> findStructureById(Long tenantId, Long companyId, Long structureId);

    boolean existsStructureByCode(Long tenantId, Long companyId, String code);

    SalaryStructureDto saveStructure(Long tenantId, Long companyId, Long existingId, SaveSalaryStructureRequest request);

    List<PayrollTaxSlabDto> findTaxSlabs(Long tenantId, Long companyId, String fiscalYearLabel, String maritalStatus);

    List<PayrollTaxSlabDto> replaceCompanyTaxSlabs(Long tenantId, Long companyId, ReplaceTaxSlabsRequest request);
}
