package com.erp.business.pos.register;

import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.business.pos.domain.PosRegister;
import com.erp.business.pos.domain.PosRegisterStatus;
import com.erp.business.pos.domain.PosSession;
import com.erp.business.pos.domain.PosSessionStatus;
import com.erp.business.pos.register.dto.CreatePosRegisterRequest;
import com.erp.business.pos.register.dto.PosRegisterResponse;
import com.erp.business.pos.register.dto.UpdatePosRegisterRequest;
import com.erp.business.pos.register.exception.DuplicatePosRegisterCodeException;
import com.erp.business.pos.register.exception.PosRegisterNotFoundException;
import com.erp.business.pos.register.exception.PosRegisterOperationException;
import com.erp.business.pos.register.infrastructure.persistence.PosRegisterRepository;
import com.erp.business.pos.register.mapper.PosRegisterMapper;
import com.erp.business.pos.session.infrastructure.persistence.PosSessionRepository;
import com.erp.business.pos.shared.security.PosRegisterPermissions;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.BranchStatus;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.security.annotation.RequiresPermission;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * POS register master use-case implementation.
 *
 * <p>Authorisation is declared per method with {@code @RequiresPermission} and
 * enforced by the shared aspect before the body runs. Code uniqueness is checked
 * here before the save and again by the database unique constraint, so a race
 * between two concurrent creates surfaces as a conflict rather than a duplicate row.
 */
@Service
@Transactional
public class PosRegisterServiceImpl implements PosRegisterService {

    private static final Set<String> NON_SELLABLE_WAREHOUSE_TYPES =
            Set.of("TRANSIT", "QUARANTINE", "RETURNS", "SCRAP");

    private final PosRegisterRepository registerRepository;
    private final PosRegisterMapper registerMapper;

    private BranchScopeGuard branchScopeGuard;
    private WarehouseService warehouseService;
    private BranchRepository branchRepository;
    private PosSessionRepository sessionRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseService(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchRepository(BranchRepository branchRepository) {
        this.branchRepository = branchRepository;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setSessionRepository(PosSessionRepository sessionRepository) {
        this.sessionRepository = sessionRepository;
    }

    public PosRegisterServiceImpl(PosRegisterRepository registerRepository, PosRegisterMapper registerMapper) {
        this.registerRepository = registerRepository;
        this.registerMapper = registerMapper;
    }

    @Override
    @RequiresPermission(PosRegisterPermissions.POS_REGISTER_CREATE)
    public PosRegisterResponse createRegister(Long tenantId, Long companyId, CreatePosRegisterRequest request) {
        String code = request.registerCode().trim().toUpperCase();

        Long resolvedBranchId = resolveRequiredWriteBranch(request.branchId());
        String resolvedBranchName = resolveBranchName(tenantId, companyId, resolvedBranchId, request.branchName());

        String resolvedWarehouseCode = request.warehouseCode() != null ? request.warehouseCode().trim() : "";
        String resolvedWarehouseName = request.warehouseName() != null ? request.warehouseName().trim() : "";

        if (warehouseService != null) {
            WarehouseService.WarehouseResponse wh = validateLinkedWarehouse(
                    request.warehouseId(), resolvedBranchId);
            resolvedWarehouseCode = wh.getCode();
            resolvedWarehouseName = wh.getName();
        }
        if (resolvedWarehouseCode.isBlank() || resolvedWarehouseName.isBlank()) {
            throw new PosRegisterOperationException(
                    HttpStatus.BAD_REQUEST,
                    "POS_REGISTER_WAREHOUSE_INVALID",
                    "Warehouse code and name could not be resolved for warehouse " + request.warehouseId());
        }

        if (registerRepository.existsByTenantIdAndCompanyIdAndRegisterCode(tenantId, companyId, code)) {
            throw new DuplicatePosRegisterCodeException(
                    "Register with code '" + code + "' already exists in this company");
        }

        PosRegister register = PosRegister.create(
                code, request.registerName(),
                request.warehouseId(), resolvedWarehouseCode, resolvedWarehouseName,
                resolvedBranchId, resolvedBranchName, request.notes());
        register.assignScope(tenantId, companyId);

        return registerMapper.toResponse(registerRepository.save(register));
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosRegisterPermissions.POS_REGISTER_VIEW)
    public PosRegisterResponse getRegisterById(Long tenantId, Long companyId, Long id) {
        return toEnrichedResponse(tenantId, companyId, load(tenantId, companyId, id));
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosRegisterPermissions.POS_REGISTER_VIEW)
    public PosRegisterResponse getRegisterByCode(Long tenantId, Long companyId, String registerCode) {
        PosRegister register = registerRepository
                .findByTenantIdAndCompanyIdAndRegisterCode(tenantId, companyId, registerCode.trim().toUpperCase())
                .orElseThrow(() -> new PosRegisterNotFoundException(
                        "Register not found with code: " + registerCode));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && register.getBranchId() != null
                && !selectedBranch.equals(register.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Register " + register.getId() + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && register.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(register.getBranchId());
        }

        return toEnrichedResponse(tenantId, companyId, register);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosRegisterPermissions.POS_REGISTER_VIEW)
    public Page<PosRegisterResponse> listRegisters(Long tenantId, Long companyId, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return toEnrichedPage(tenantId, companyId,
                    registerRepository.findByTenantIdAndCompanyIdAndBranchId(tenantId, companyId, selectedBranch, pageable));
        }
        return toEnrichedPage(tenantId, companyId,
                registerRepository.findByTenantIdAndCompanyId(tenantId, companyId, pageable));
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosRegisterPermissions.POS_REGISTER_VIEW)
    public Page<PosRegisterResponse> listRegistersByStatus(Long tenantId, Long companyId,
                                                           PosRegisterStatus status, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return toEnrichedPage(tenantId, companyId,
                    registerRepository.filterRegistersByBranchNoTerm(tenantId, companyId, status, selectedBranch, pageable));
        }
        return toEnrichedPage(tenantId, companyId,
                registerRepository.findByTenantIdAndCompanyIdAndStatus(tenantId, companyId, status, pageable));
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosRegisterPermissions.POS_REGISTER_VIEW)
    public List<PosRegisterResponse> listActiveRegisters(Long tenantId, Long companyId) {
        Long selectedBranch = resolveReadBranch();
        List<PosRegister> registers = selectedBranch != null
                ? registerRepository.findByTenantIdAndCompanyIdAndBranchIdAndStatus(
                        tenantId, companyId, selectedBranch, PosRegisterStatus.ACTIVE)
                : registerRepository.findByTenantIdAndCompanyIdAndStatus(
                        tenantId, companyId, PosRegisterStatus.ACTIVE);
        return toEnrichedList(tenantId, companyId, registers);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosRegisterPermissions.POS_REGISTER_VIEW)
    public Page<PosRegisterResponse> searchRegisters(Long tenantId, Long companyId, String term, Pageable pageable) {
        return filterRegisters(tenantId, companyId, null, term, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosRegisterPermissions.POS_REGISTER_VIEW)
    public Page<PosRegisterResponse> filterRegisters(Long tenantId, Long companyId,
                                                     PosRegisterStatus status,
                                                     String term,
                                                     Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        String cleanTerm = (term != null && !term.isBlank()) ? term.trim() : null;
        if (selectedBranch != null) {
            if (cleanTerm == null) {
                return toEnrichedPage(tenantId, companyId,
                        registerRepository.filterRegistersByBranchNoTerm(tenantId, companyId, status, selectedBranch, pageable));
            }
            return toEnrichedPage(tenantId, companyId,
                    registerRepository.filterRegistersByBranchWithPattern(
                            tenantId, companyId, status, "%" + cleanTerm.toLowerCase() + "%", selectedBranch, pageable));
        }
        if (cleanTerm == null) {
            return toEnrichedPage(tenantId, companyId,
                    registerRepository.filterRegistersNoTerm(tenantId, companyId, status, pageable));
        }
        return toEnrichedPage(tenantId, companyId,
                registerRepository.filterRegistersWithPattern(tenantId, companyId, status, "%" + cleanTerm.toLowerCase() + "%", pageable));
    }

    @Override
    @RequiresPermission(PosRegisterPermissions.POS_REGISTER_UPDATE)
    public PosRegisterResponse updateRegister(Long tenantId, Long companyId, Long id, UpdatePosRegisterRequest request) {
        PosRegister register = load(tenantId, companyId, id);

        Long targetBranchId = request.branchId() != null ? request.branchId() : register.getBranchId();
        String targetBranchName = request.branchName();

        if (request.branchId() != null && !request.branchId().equals(register.getBranchId())) {
            if (register.hasOpenSession()) {
                throw new PosRegisterOperationException(
                        "Close the open POS session before changing register '" + register.getRegisterCode() + "' to another branch.");
            }
            if (branchScopeGuard != null) {
                branchScopeGuard.assertBranchAccess(request.branchId());
            }
            if (warehouseService != null) {
                warehouseService.findById(register.getWarehouseId()).ifPresent(wh -> {
                    if (wh.getBranchId() != null && !request.branchId().equals(wh.getBranchId())) {
                        throw new PosRegisterOperationException(
                                HttpStatus.CONFLICT,
                                "POS_REGISTER_BRANCH_WAREHOUSE_MISMATCH",
                                "Register warehouse '" + wh.getCode() + "' belongs to branch "
                                        + wh.getBranchId() + " and cannot be reassigned to branch " + request.branchId());
                    }
                });
            }
            targetBranchName = resolveBranchName(tenantId, companyId, request.branchId(), request.branchName());
        } else if (targetBranchId != null && (targetBranchName == null || targetBranchName.isBlank())) {
            targetBranchName = register.getBranchName();
        }

        register.updateDetails(request.registerName(), targetBranchId, targetBranchName, request.notes());
        return registerMapper.toResponse(registerRepository.save(register));
    }

    @Override
    @RequiresPermission(PosRegisterPermissions.POS_REGISTER_MANAGE)
    public PosRegisterResponse activateRegister(Long tenantId, Long companyId, Long id) {
        PosRegister register = load(tenantId, companyId, id);
        register.activate();
        return registerMapper.toResponse(registerRepository.save(register));
    }

    @Override
    @RequiresPermission(PosRegisterPermissions.POS_REGISTER_MANAGE)
    public PosRegisterResponse deactivateRegister(Long tenantId, Long companyId, Long id) {
        PosRegister register = load(tenantId, companyId, id);
        register.deactivate();
        return registerMapper.toResponse(registerRepository.save(register));
    }

    private Long resolveReadBranch() {
        if (branchScopeGuard != null) {
            return branchScopeGuard.resolveAuthorizedReadBranch(null, true);
        }
        return BranchReadScope.resolveReadBranchId();
    }

    private Long resolveRequiredWriteBranch(Long requestedBranchId) {
        if (branchScopeGuard != null) {
            return branchScopeGuard.resolveWritableBranch(requestedBranchId);
        }
        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null) {
            if (requestedBranchId != null && !selectedBranch.equals(requestedBranchId)) {
                throw new UnauthorizedBranchAccessException(
                        "Branch " + requestedBranchId + " does not match selected branch " + selectedBranch);
            }
            return selectedBranch;
        }
        if (requestedBranchId != null) {
            return requestedBranchId;
        }
        throw new MissingBranchContextException();
    }

    private String resolveBranchName(Long tenantId, Long companyId, Long branchId, String fallbackName) {
        if (branchRepository != null && branchId != null) {
            Branch branch = branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, branchId)
                    .orElseThrow(() -> new PosRegisterOperationException(
                            HttpStatus.BAD_REQUEST,
                            "POS_REGISTER_BRANCH_INVALID",
                            "Branch " + branchId + " was not found in the active company."));
            if (branch.getStatus() == BranchStatus.INACTIVE) {
                throw new PosRegisterOperationException(
                        HttpStatus.CONFLICT,
                        "POS_REGISTER_BRANCH_INACTIVE",
                        "Branch '" + branch.getBranchName() + "' is inactive and cannot host a POS register.");
            }
            return branch.getBranchName();
        }
        return fallbackName != null && !fallbackName.isBlank() ? fallbackName.trim() : null;
    }

    private WarehouseService.WarehouseResponse validateLinkedWarehouse(Long warehouseId, Long branchId) {
        WarehouseService.WarehouseResponse warehouse = warehouseService.findById(warehouseId)
                .orElseThrow(() -> new PosRegisterOperationException(
                        HttpStatus.BAD_REQUEST,
                        "POS_REGISTER_WAREHOUSE_INVALID",
                        "Selected warehouse " + warehouseId + " is not available in your active company and branch scope."));
        if (!Boolean.TRUE.equals(warehouse.getIsActive())) {
            throw new PosRegisterOperationException(
                    HttpStatus.CONFLICT,
                    "POS_REGISTER_WAREHOUSE_INACTIVE",
                    "Warehouse '" + warehouse.getCode() + "' is inactive and cannot be linked to a POS register.");
        }
        String warehouseType = warehouse.getWarehouseType();
        if (warehouseType != null && NON_SELLABLE_WAREHOUSE_TYPES.contains(warehouseType.toUpperCase())) {
            throw new PosRegisterOperationException(
                    HttpStatus.BAD_REQUEST,
                    "POS_REGISTER_WAREHOUSE_NON_SELLABLE",
                    "Warehouse '" + warehouse.getCode() + "' (" + warehouseType + ") is not a sellable warehouse.");
        }
        if (warehouse.getBranchId() != null && branchId != null && !branchId.equals(warehouse.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Warehouse '" + warehouse.getCode() + "' belongs to branch " + warehouse.getBranchId()
                            + " and cannot be linked to a register in branch " + branchId);
        }
        return warehouse;
    }

    private PosRegister load(Long tenantId, Long companyId, Long id) {
        PosRegister register = registerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new PosRegisterNotFoundException("Register not found with ID: " + id));

        if (branchScopeGuard != null) {
            branchScopeGuard.assertEntityBranchAccess(register.getBranchId());
            return register;
        }
        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && register.getBranchId() != null
                && !selectedBranch.equals(register.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Register " + id + " does not belong to branch " + selectedBranch);
        }

        return register;
    }

    private PosRegisterResponse toEnrichedResponse(Long tenantId, Long companyId, PosRegister register) {
        if (register == null) {
            return null;
        }
        List<PosRegisterResponse> enriched = toEnrichedList(tenantId, companyId, List.of(register));
        return enriched.isEmpty() ? registerMapper.toResponse(register) : enriched.get(0);
    }

    private Page<PosRegisterResponse> toEnrichedPage(Long tenantId, Long companyId, Page<PosRegister> page) {
        List<PosRegisterResponse> enriched = toEnrichedList(tenantId, companyId, page.getContent());
        return new org.springframework.data.domain.PageImpl<>(enriched, page.getPageable(), page.getTotalElements());
    }

    private List<PosRegisterResponse> toEnrichedList(Long tenantId, Long companyId, List<PosRegister> registers) {
        if (registers == null || registers.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, PosSession> openSessionsByRegister = Collections.emptyMap();
        if (sessionRepository != null) {
            List<Long> registerIds = registers.stream()
                    .map(PosRegister::getId)
                    .filter(Objects::nonNull)
                    .toList();
            if (!registerIds.isEmpty()) {
                Map<Long, PosSession> map = new HashMap<>();
                for (PosSession openSession : sessionRepository.findByTenantIdAndCompanyIdAndRegisterIdInAndStatus(
                        tenantId, companyId, registerIds, PosSessionStatus.OPEN)) {
                    map.putIfAbsent(openSession.getRegisterId(), openSession);
                }
                openSessionsByRegister = map;
            }
        }
        final Map<Long, PosSession> sessionsMap = openSessionsByRegister;
        return registers.stream()
                .map(reg -> {
                    PosSession openSession = sessionsMap.get(reg.getId());
                    if (openSession != null && reg.getBranchId() != null && openSession.getBranchId() != null
                            && !reg.getBranchId().equals(openSession.getBranchId())) {
                        openSession = null;
                    }
                    return registerMapper.toResponse(reg, openSession);
                })
                .toList();
    }
}
