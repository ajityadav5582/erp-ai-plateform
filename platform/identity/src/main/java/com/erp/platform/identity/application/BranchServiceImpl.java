package com.erp.platform.identity.application;

import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.platform.identity.application.dto.BranchListResponse;
import com.erp.platform.identity.application.dto.BranchResponse;
import com.erp.platform.identity.application.dto.CreateBranchRequest;
import com.erp.platform.identity.application.dto.UpdateBranchRequest;
import com.erp.platform.identity.application.mapper.BranchMapper;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.BranchStatus;
import com.erp.platform.identity.domain.UserBranch;
import com.erp.platform.identity.domain.exception.BranchNotFoundException;
import com.erp.platform.identity.domain.exception.CannotDeleteBranchException;
import com.erp.platform.identity.domain.exception.DuplicateBranchCodeException;
import com.erp.platform.identity.domain.exception.DuplicateBranchNameException;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserBranchRepository;
import com.erp.platform.identity.infrastructure.persistence.DepartmentRepository;
import com.erp.platform.security.authentication.AuthenticatedUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Implementation of BranchService.
 *
 * <p>All reads and writes are scoped to {@code (tenantId, companyId)} so that
 * switching the active company in the UI switches the branch list as well.
 *
 * @since 1.0.0
 */
@Service
@Transactional
@Slf4j
public class BranchServiceImpl implements BranchService {

    private final BranchRepository branchRepository;
    private final DepartmentRepository departmentRepository;
    private final BranchMapper branchMapper;
    private final UserBranchRepository userBranchRepository;
    private BranchAccessEvaluator branchAccessEvaluator;
    private WarehouseService warehouseService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchAccessEvaluator(BranchAccessEvaluator branchAccessEvaluator) {
        this.branchAccessEvaluator = branchAccessEvaluator;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseService(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }

    public BranchServiceImpl(BranchRepository branchRepository,
                             DepartmentRepository departmentRepository,
                             BranchMapper branchMapper) {
        this(branchRepository, departmentRepository, branchMapper, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public BranchServiceImpl(BranchRepository branchRepository,
                             DepartmentRepository departmentRepository,
                             BranchMapper branchMapper,
                             UserBranchRepository userBranchRepository) {
        this.branchRepository = branchRepository;
        this.departmentRepository = departmentRepository;
        this.branchMapper = branchMapper;
        this.userBranchRepository = userBranchRepository;
    }

    @Override
    public BranchResponse createBranch(Long tenantId, Long companyId, CreateBranchRequest request) {
        // The domain stores the code upper-cased and the name trimmed, so the
        // uniqueness probe has to use the same form. Comparing the raw input let
        // "ktm" and "KTM" both pass the check and then collide on the unique
        // index as a 500 instead of a 409.
        String code = request.branchCode().trim().toUpperCase();
        String name = request.branchName().trim();

        if (branchRepository.existsByTenantIdAndCompanyIdAndBranchCode(tenantId, companyId, code)) {
            throw new DuplicateBranchCodeException(
                "Branch with code '" + code + "' already exists for this company"
            );
        }
        if (branchRepository.existsByTenantIdAndCompanyIdAndBranchName(tenantId, companyId, name)) {
            throw new DuplicateBranchNameException(
                "Branch with name '" + name + "' already exists for this company"
            );
        }

        Branch branch = branchMapper.toEntity(request, tenantId, companyId);
        Branch savedBranch = branchRepository.save(branch);
        assignCreatorIfAuthenticated(tenantId, companyId, savedBranch.getId());
        if (!Boolean.FALSE.equals(request.autoProvisionWarehouse()) && savedBranch.getDefaultWarehouseId() == null) {
            provisionDefaultBranchWarehouse(tenantId, companyId, savedBranch);
        }
        return branchMapper.toResponse(savedBranch);
    }

    private void provisionDefaultBranchWarehouse(Long tenantId, Long companyId, Branch branch) {
        if (warehouseService == null || branch == null || branch.getId() == null) {
            return;
        }
        String baseCode = ("WH-" + branch.getBranchCode()).toUpperCase();
        if (baseCode.length() > 64) {
            baseCode = baseCode.substring(0, 64);
        }
        String warehouseName = branch.getBranchName() + " Store";
        try {
            WarehouseService.WarehouseResponse warehouse = createBranchStore(tenantId, companyId, branch, baseCode, warehouseName);
            if (warehouse != null && warehouse.getId() != null) {
                branch.assignDefaultWarehouse(warehouse.getId());
                branchRepository.save(branch);
            }
        } catch (Exception ex) {
            String fallbackCode = baseCode + "-" + branch.getId();
            if (fallbackCode.length() > 64) {
                fallbackCode = fallbackCode.substring(0, 64);
            }
            try {
                WarehouseService.WarehouseResponse warehouse = createBranchStore(
                        tenantId, companyId, branch, fallbackCode, warehouseName + " (" + branch.getBranchCode() + ")");
                if (warehouse != null && warehouse.getId() != null) {
                    branch.assignDefaultWarehouse(warehouse.getId());
                    branchRepository.save(branch);
                }
            } catch (Exception fallbackEx) {
                log.warn("Failed to auto-provision default store warehouse for branch {} (id={}): {}",
                        branch.getBranchCode(), branch.getId(), fallbackEx.getMessage());
            }
        }
    }

    private WarehouseService.WarehouseResponse createBranchStore(
            Long tenantId, Long companyId, Branch branch, String code, String name) {
        return warehouseService.createWarehouse(
                tenantId, companyId,
                new WarehouseService.WarehouseCreateRequest() {
                    @Override public String getCode() { return code; }
                    @Override public String getName() { return name; }
                    @Override public String getDescription() { return branch.getAddress(); }
                    @Override public String getAddress() { return branch.getAddress(); }
                    @Override public String getWarehouseType() { return "GENERAL"; }
                    @Override public Boolean getIsActive() { return true; }
                    @Override public Boolean getIsDefault() { return false; }
                    @Override public Long getBranchId() { return branch.getId(); }
                    @Override public Boolean getAllowNegativeStock() { return false; }
                });
    }

    @Override
    @Transactional(readOnly = true)
    public BranchResponse getBranchById(Long tenantId, Long companyId, Long branchId) {
        Branch branch = requireBranch(tenantId, companyId, branchId);
        return branchMapper.toResponse(branch);
    }

    @Override
    @Transactional(readOnly = true)
    public BranchResponse getBranchByCode(Long tenantId, Long companyId, String branchCode) {
        Branch branch = branchRepository.findByTenantIdAndCompanyIdAndBranchCode(
                tenantId, companyId, branchCode.trim().toUpperCase())
            .orElseThrow(() -> new BranchNotFoundException(
                "Branch not found with code: " + branchCode + " for the selected company"
            ));
        return branchMapper.toResponse(branch);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<BranchListResponse> listBranches(Long tenantId, Long companyId, Pageable pageable) {
        return branchRepository.findByTenantIdAndCompanyId(tenantId, companyId, pageable)
            .map(branchMapper::toListResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.List<BranchListResponse> listMyBranches(Long tenantId, Long companyId, Long userId) {
        if (userBranchRepository == null) {
            return java.util.List.of();
        }
        java.util.Map<Long, Boolean> primaryByBranch = userBranchRepository.findByTenantIdAndUserId(tenantId, userId).stream()
                .filter(assignment -> companyId.equals(assignment.getCompanyId()))
                .collect(java.util.stream.Collectors.toMap(
                        UserBranch::getBranchId,
                        UserBranch::isPrimary,
                        (existing, replacement) -> existing || replacement));

        if (branchAccessEvaluator != null && branchAccessEvaluator.hasAllBranchAccess()) {
            return branchRepository.findByTenantIdAndCompanyId(tenantId, companyId).stream()
                    .filter(b -> b.getStatus() == BranchStatus.ACTIVE)
                    .map(branch -> branchMapper.toListResponse(
                            branch, Boolean.TRUE.equals(primaryByBranch.get(branch.getId()))))
                    .toList();
        }

        if (primaryByBranch.isEmpty()) {
            return java.util.List.of();
        }
        return primaryByBranch.keySet().stream()
                .map(id -> branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id))
                .filter(java.util.Optional::isPresent)
                .map(branch -> branchMapper.toListResponse(branch.get(),
                        Boolean.TRUE.equals(primaryByBranch.get(branch.get().getId()))))
                .toList();
    }

    private void assignCreatorIfAuthenticated(Long tenantId, Long companyId, Long branchId) {
        if (userBranchRepository == null || branchId == null) {
            return;
        }
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AuthenticatedUser principal)) {
            return;
        }
        Long userId;
        try {
            userId = Long.parseLong(principal.getUserId());
        } catch (NumberFormatException ex) {
            return;
        }
        boolean exists = userBranchRepository.existsByTenantIdAndCompanyIdAndUserIdAndBranchId(
                tenantId, companyId, userId, branchId);
        if (exists) {
            return;
        }
        boolean hasAnyInCompany = userBranchRepository.findByTenantIdAndUserId(tenantId, userId).stream()
                .anyMatch(ub -> companyId.equals(ub.getCompanyId()));
        UserBranch assignment = UserBranch.assign(
                UUID.randomUUID(),
                userId,
                branchId,
                tenantId,
                companyId,
                "system",
                Instant.now(),
                !hasAnyInCompany
        );
        userBranchRepository.save(assignment);
    }

    @Override
    public BranchResponse updateBranch(Long tenantId, Long companyId, Long branchId, UpdateBranchRequest request) {
        Branch branch = requireBranch(tenantId, companyId, branchId);

        // Normalise exactly as the domain does before probing for duplicates,
        // and skip the probe when the value did not actually change.
        if (request.branchCode() != null && !request.branchCode().isBlank()) {
            String code = request.branchCode().trim().toUpperCase();
            if (!code.equals(branch.getBranchCode())
                    && branchRepository.existsByTenantIdAndCompanyIdAndBranchCode(tenantId, companyId, code)) {
                throw new DuplicateBranchCodeException(
                    "Branch with code '" + code + "' already exists for this company"
                );
            }
        }
        if (request.branchName() != null && !request.branchName().isBlank()) {
            String name = request.branchName().trim();
            if (!name.equalsIgnoreCase(branch.getBranchName())
                    && branchRepository.existsByTenantIdAndCompanyIdAndBranchName(tenantId, companyId, name)) {
                throw new DuplicateBranchNameException(
                    "Branch with name '" + name + "' already exists for this company"
                );
            }
        }

        // Mutate the managed entity in place. branch.toBuilder() drops the id and
        // version inherited from OptimisticLock, so save() called persist() and
        // every update inserted a second branch row instead of updating one.
        branch.updateDetails(
            request.branchCode(), request.branchName(), request.address(), request.wardNo());
        if (request.provinceId() != null) {
            branch.updateGeography(
                request.provinceId(),
                request.districtId(),
                request.localLevelId()
            );
        } else if (request.districtId() != null || request.localLevelId() != null) {
            branch.updateGeography(
                branch.getProvinceId(),
                request.districtId() != null ? request.districtId() : branch.getDistrictId(),
                request.localLevelId() != null ? request.localLevelId() : branch.getLocalLevelId()
            );
        }

        Branch savedBranch = branchRepository.save(branch);
        return branchMapper.toResponse(savedBranch);
    }

    @Override
    public BranchResponse activateBranch(Long tenantId, Long companyId, Long branchId) {
        Branch branch = requireBranch(tenantId, companyId, branchId);
        branch.activate();
        Branch savedBranch = branchRepository.save(branch);
        return branchMapper.toResponse(savedBranch);
    }

    @Override
    public BranchResponse deactivateBranch(Long tenantId, Long companyId, Long branchId) {
        Branch branch = requireBranch(tenantId, companyId, branchId);
        branch.deactivate();
        Branch savedBranch = branchRepository.save(branch);
        return branchMapper.toResponse(savedBranch);
    }

    @Override
    public void deleteBranch(Long tenantId, Long companyId, Long branchId) {
        Branch branch = requireBranch(tenantId, companyId, branchId);

        // departments.branch_id is ON DELETE RESTRICT, so deleting a branch that
        // still has departments surfaced as a raw constraint violation (500).
        // Check up front and report a 409 the caller can act on.
        if (departmentRepository.existsByTenantIdAndBranchId(tenantId, branchId)) {
            throw new CannotDeleteBranchException(
                "Branch " + branchId + " still has departments. Move or delete them first.");
        }

        branchRepository.delete(branch);
    }

    /**
     * Loads a branch, rejecting it when it belongs to another company of the
     * same tenant. Without the company predicate a user who switched company
     * could still read or mutate the previous company's branches by id.
     */
    private Branch requireBranch(Long tenantId, Long companyId, Long branchId) {
        return branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, branchId)
            .orElseThrow(() -> new BranchNotFoundException("Branch not found with ID: " + branchId));
    }
}
