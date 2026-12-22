package com.erp.business.inventory.warehouse.service;

import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.domain.WarehouseType;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.business.inventory.warehouse.dto.CreateWarehouseRequest;
import com.erp.business.inventory.warehouse.dto.TransferDestinationWarehouseResponse;
import com.erp.business.inventory.warehouse.dto.UpdateWarehouseRequest;
import com.erp.business.inventory.warehouse.dto.WarehouseResponse;
import com.erp.business.inventory.warehouse.exception.DuplicateWarehouseCodeException;
import com.erp.business.inventory.warehouse.exception.DuplicateWarehouseNameException;
import com.erp.business.inventory.warehouse.exception.WarehouseNotFoundException;
import com.erp.business.inventory.warehouse.exception.WarehouseOperationException;
import com.erp.business.inventory.warehouse.mapper.WarehouseMapper;
import com.erp.platform.business.inventory.WarehouseUsageChecker;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Warehouse management, including the single-default-per-company guarantee.
 *
 * <p><strong>Provisioning is on demand, not on company creation.</strong> A company is
 * created by the identity service in a different transaction, so there is no hook here
 * to run synchronously, and an event would be lost whenever the broker is down.
 * Instead every consumer of a warehouse asks for the default through
 * {@link #getOrCreateDefault(Long, Long, Long)}, which mints one if the company has
 * none. The guarantee then holds without depending on any event arriving.
 */
@Service
@Transactional
@Slf4j
public class WarehouseServiceImpl implements WarehouseService {

    private final WarehouseRepository warehouseRepository;
    private final WarehouseMapper warehouseMapper;
    private BranchScopeGuard branchScopeGuard;
    private WarehouseUsageChecker warehouseUsageChecker;
    private BranchRepository branchRepository;

    /**
     * Runs the provisioning insert on its own transaction so a lost race can be caught
     * and recovered from. See {@link #provisionDefault} for why that matters.
     */
    private final TransactionTemplate requiresNew;

    public WarehouseServiceImpl(WarehouseRepository warehouseRepository,
                                WarehouseMapper warehouseMapper,
                                PlatformTransactionManager transactionManager) {
        this.warehouseRepository = warehouseRepository;
        this.warehouseMapper = warehouseMapper;
        this.branchScopeGuard = null;
        this.requiresNew = new TransactionTemplate(transactionManager);
        this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseUsageChecker(WarehouseUsageChecker warehouseUsageChecker) {
        this.warehouseUsageChecker = warehouseUsageChecker;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchRepository(BranchRepository branchRepository) {
        this.branchRepository = branchRepository;
    }


    @Override
    public WarehouseResponse createWarehouse(Long tenantId, Long companyId,
                                             CreateWarehouseRequest request) {
        String code = normalizeCode(request.code());
        Long resolvedBranchId = resolveWritableWarehouseBranch(tenantId, companyId, request.branchId());

        if (warehouseRepository.existsByTenantIdAndCompanyIdAndCode(tenantId, companyId, code)) {
            throw new DuplicateWarehouseCodeException(
                    "Warehouse with code '" + code + "' already exists in this company");
        }

        String name = request.name().trim();
        if (warehouseRepository.existsByTenantIdAndCompanyIdAndName(tenantId, companyId, name)) {
            throw new DuplicateWarehouseNameException(
                    "Warehouse with name '" + name + "' already exists in this company");
        }

        Warehouse warehouse = Warehouse.create(
                tenantId, companyId, code, name, request.type(),
                resolvedBranchId, request.address(), request.phone());

        if (Boolean.TRUE.equals(request.allowNegativeStock())) {
            warehouse.setAllowNegativeStock(true);
        }

        Warehouse saved = warehouseRepository.save(warehouse);

        if (branchRepository != null && saved.getBranchId() != null
                && (saved.getType() == WarehouseType.GENERAL || saved.getType() == WarehouseType.COLD_STORAGE)) {
            branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, saved.getBranchId())
                    .ifPresent(branch -> {
                        if (branch.getDefaultWarehouseId() == null) {
                            branch.assignDefaultWarehouse(saved.getId());
                            branchRepository.save(branch);
                        }
                    });
        }

        return warehouseMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public WarehouseResponse getOrCreateDefault(Long tenantId, Long companyId, Long branchId) {
        validateScope(tenantId, companyId);

        Long effectiveBranchId = branchId != null ? branchId : BranchReadScope.resolveReadBranchId();
        if (effectiveBranchId != null && branchScopeGuard != null) {
            branchScopeGuard.assertBranchAccess(effectiveBranchId);
        }

        if (effectiveBranchId != null && branchRepository != null) {
            Warehouse branchDefault = branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, effectiveBranchId)
                    .map(Branch::getDefaultWarehouseId)
                    .flatMap(whId -> warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, whId))
                    .filter(w -> Boolean.TRUE.equals(w.getIsActive()))
                    .orElse(null);
            if (branchDefault != null) {
                return warehouseMapper.toResponse(branchDefault);
            }
        }

        if (effectiveBranchId != null) {
            List<Warehouse> branchWarehouses = warehouseRepository
                    .findByTenantIdAndCompanyIdAndBranchIdAndIsActiveTrueOrderByCodeAsc(
                            tenantId, companyId, effectiveBranchId);
            if (!branchWarehouses.isEmpty()) {
                return warehouseMapper.toResponse(branchWarehouses.get(0));
            }
        }

        Warehouse existingCompanyDefault = warehouseRepository.findDefaultWarehouse(tenantId, companyId)
                .orElse(null);
        if (existingCompanyDefault != null) {
            if (effectiveBranchId != null && !effectiveBranchId.equals(existingCompanyDefault.getBranchId())) {
                throw new WarehouseNotFoundException(
                        "No active warehouse configured for branch " + effectiveBranchId);
            }
            return warehouseMapper.toResponse(existingCompanyDefault);
        }

        return warehouseMapper.toResponse(provisionDefault(tenantId, companyId, effectiveBranchId));
    }

    /**
     * Inserts the default and returns it, tolerating the case where a concurrent
     * caller got there first.
     *
     * <p><strong>How the race is handled.</strong> Two requests can both find no default
     * and both try to insert. {@code uk_warehouses_tenant_company_default} stops the
     * loser, and rather than surfacing a confusing conflict it re-reads and returns the
     * winner's row. Losing that race is the normal outcome under concurrency, not an
     * error.
     *
     * <p><strong>Why the insert needs its own transaction.</strong> It runs through an
     * explicit {@link TransactionTemplate} rather than a {@code REQUIRES_NEW} method on
     * this class: a self-invoked {@code @Transactional} method bypasses the Spring
     * proxy entirely and would silently join the caller's transaction. That matters
     * because a constraint violation marks the surrounding transaction rollback-only -
     * the re-read would then find nothing and the caller would see a spurious failure
     * instead of the default. Isolating the insert keeps the recovery possible.
     *
     * <p>The read runs outside that inner transaction, after the insert has committed,
     * so it is guaranteed to observe the winner's row.
     */
    private Warehouse provisionDefault(Long tenantId, Long companyId, Long branchId) {
        try {
            return requiresNew.execute(status -> warehouseRepository.saveAndFlush(
                    Warehouse.defaultFor(tenantId, companyId, branchId)));
        } catch (DataIntegrityViolationException ex) {
            log.debug("Lost the race to provision the default warehouse for company {}; "
                    + "re-reading the winner", companyId);
            return warehouseRepository.findDefaultWarehouse(tenantId, companyId)
                    .orElseThrow(() -> new IllegalStateException(
                            "Failed to provision a default warehouse for company " + companyId
                                    + " and none exists", ex));
        }
    }

    @Override
    public WarehouseResponse setDefaultWarehouse(Long tenantId, Long companyId, Long id) {
        validateScope(tenantId, companyId);

        // Lock the company's whole warehouse set first. Promoting means demoting the
        // incumbent and promoting the challenger, and without the lock two concurrent
        // promotions both demote and then both promote - tripping the single-default
        // constraint and failing a request the caller made correctly. One to a handful
        // of rows, so the lock is cheap.
        List<Warehouse> locked = warehouseRepository.findAllForUpdate(tenantId, companyId);

        Warehouse target = locked.stream()
                .filter(w -> w.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new WarehouseNotFoundException(
                        "Warehouse not found with ID: " + id));

        if (Boolean.TRUE.equals(target.getIsDefault())) {
            return warehouseMapper.toResponse(target);
        }

        for (Warehouse warehouse : locked) {
            if (Boolean.TRUE.equals(warehouse.getIsDefault())) {
                warehouse.clearDefault();
            }
        }

        try {
            target.markAsDefault();
        } catch (IllegalStateException ex) {
            // An inactive warehouse cannot receive goods, so promoting it would leave
            // the company with a default nothing can be booked into.
            throw new WarehouseOperationException(ex.getMessage(), ex);
        }

        return warehouseMapper.toResponse(warehouseRepository.save(target));
    }

    @Override
    public WarehouseResponse setBranchDefaultWarehouse(Long tenantId, Long companyId, Long id) {
        validateScope(tenantId, companyId);
        Warehouse warehouse = requireWarehouse(tenantId, companyId, id);
        if (warehouse.getBranchId() == null) {
            throw new WarehouseOperationException(
                    "Warehouse " + warehouse.getCode() + " is company-wide and cannot be set as a branch default");
        }
        if (!Boolean.TRUE.equals(warehouse.getIsActive())) {
            throw new WarehouseOperationException(
                    "Warehouse " + warehouse.getCode() + " is inactive and cannot be the branch default");
        }
        if (branchScopeGuard != null) {
            branchScopeGuard.assertBranchAccess(warehouse.getBranchId());
        }
        if (branchRepository != null) {
            Branch branch = branchRepository.findByTenantIdAndCompanyIdAndId(
                            tenantId, companyId, warehouse.getBranchId())
                    .orElseThrow(() -> new WarehouseOperationException(
                            "Owning branch " + warehouse.getBranchId() + " was not found"));
            branch.assignDefaultWarehouse(warehouse.getId());
            branchRepository.save(branch);
        }
        return warehouseMapper.toResponse(warehouse);
    }

    @Override
    @Transactional(readOnly = true)
    public WarehouseResponse getWarehouseById(Long tenantId, Long companyId, Long id) {
        return warehouseMapper.toResponse(requireWarehouse(tenantId, companyId, id));
    }

    @Override
    @Transactional(readOnly = true)
    public WarehouseResponse getWarehouseByCode(Long tenantId, Long companyId, String code) {
        Warehouse warehouse = warehouseRepository
                .findByTenantIdAndCompanyIdAndCode(tenantId, companyId, normalizeCode(code))
                .orElseThrow(() -> new WarehouseNotFoundException(
                        "Warehouse not found with code: " + code));
        assertWarehouseBranchAccess(warehouse);
        return warehouseMapper.toResponse(warehouse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<WarehouseResponse> listWarehouses(Long tenantId, Long companyId,
                                                  boolean includeAllBranches, Pageable pageable) {
        if (includeAllBranches) {
            if (!canAccessAllBranches()) {
                throw new UnauthorizedBranchAccessException(
                        "Only company-wide administrators can list warehouses across all branches");
            }
            return warehouseRepository.findByTenantIdAndCompanyId(tenantId, companyId, pageable)
                    .map(warehouseMapper::toResponse);
        }
        Long selectedBranch = requireReadBranch();
        return warehouseRepository.findByTenantIdAndCompanyIdAndBranchId(
                        tenantId, companyId, selectedBranch, pageable)
                .map(warehouseMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WarehouseResponse> listActiveWarehouses(Long tenantId, Long companyId,
                                                        boolean includeAllBranches) {
        if (includeAllBranches) {
            if (!canAccessAllBranches()) {
                throw new UnauthorizedBranchAccessException(
                        "Only company-wide administrators can list warehouses across all branches");
            }
            return warehouseRepository
                    .findByTenantIdAndCompanyIdAndIsActiveTrueOrderByCodeAsc(tenantId, companyId)
                    .stream()
                    .map(warehouseMapper::toResponse)
                    .toList();
        }
        Long selectedBranch = requireReadBranch();
        return warehouseRepository
                .findByTenantIdAndCompanyIdAndBranchIdAndIsActiveTrueOrderByCodeAsc(tenantId, companyId, selectedBranch)
                .stream()
                .map(warehouseMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<TransferDestinationWarehouseResponse> listTransferDestinations(Long tenantId, Long companyId) {
        validateScope(tenantId, companyId);
        if (!canAccessAllBranches()) {
            requireReadBranch();
        }
        List<Warehouse> warehouses = warehouseRepository
                .findByTenantIdAndCompanyIdAndIsActiveTrueOrderByCodeAsc(tenantId, companyId);
        Map<Long, Branch> branchMap = branchRepository != null
                ? branchRepository.findByTenantIdAndCompanyId(tenantId, companyId).stream()
                        .collect(Collectors.toMap(Branch::getId, b -> b, (a, b) -> a))
                : Map.of();
        return warehouses.stream()
                .map(w -> {
                    Branch branch = w.getBranchId() != null ? branchMap.get(w.getBranchId()) : null;
                    return new TransferDestinationWarehouseResponse(
                            w.getId(),
                            w.getTenantId(),
                            w.getCompanyId(),
                            w.getCode(),
                            w.getName(),
                            w.getType(),
                            w.getBranchId(),
                            branch != null ? branch.getBranchCode() : null,
                            branch != null ? branch.getBranchName() : null,
                            w.getIsActive(),
                            w.getIsDefault()
                    );
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<WarehouseResponse> listWarehousesByBranch(Long tenantId, Long companyId, Long branchId) {
        Long authorizedBranch = branchScopeGuard != null
                ? branchScopeGuard.resolveAuthorizedReadBranch(branchId, true)
                : branchId;
        if (authorizedBranch == null) {
            return warehouseRepository
                    .findByTenantIdAndCompanyIdAndIsActiveTrueOrderByCodeAsc(tenantId, companyId)
                    .stream()
                    .map(warehouseMapper::toResponse)
                    .toList();
        }
        return warehouseRepository
                .findByTenantIdAndCompanyIdAndBranchIdOrderByCodeAsc(tenantId, companyId, authorizedBranch)
                .stream()
                .map(warehouseMapper::toResponse)
                .toList();
    }

    @Override
    public WarehouseResponse updateWarehouse(Long tenantId, Long companyId, Long id,
                                             UpdateWarehouseRequest request) {
        Warehouse warehouse = requireWarehouse(tenantId, companyId, id);

        if (request.code() != null && !request.code().isBlank()) {
            String code = normalizeCode(request.code());
            if (!code.equals(warehouse.getCode())
                    && warehouseRepository.existsByTenantIdAndCompanyIdAndCode(
                            tenantId, companyId, code)) {
                throw new DuplicateWarehouseCodeException(
                        "Warehouse with code '" + code + "' already exists in this company");
            }
        }

        if (request.name() != null && !request.name().isBlank()) {
            String name = request.name().trim();
            if (!name.equalsIgnoreCase(warehouse.getName())
                    && warehouseRepository.existsByTenantIdAndCompanyIdAndName(
                            tenantId, companyId, name)) {
                throw new DuplicateWarehouseNameException(
                        "Warehouse with name '" + name + "' already exists in this company");
            }
        }

        warehouse.updateDetails(request.code(), request.name(), request.type(),
                null, request.address(), request.phone());

        return warehouseMapper.toResponse(warehouseRepository.save(warehouse));
    }

    @Override
    public WarehouseResponse activateWarehouse(Long tenantId, Long companyId, Long id) {
        Warehouse warehouse = requireWarehouse(tenantId, companyId, id);
        if (Boolean.TRUE.equals(warehouse.getIsActive())) {
            return warehouseMapper.toResponse(warehouse);
        }
        warehouse.activate();
        return warehouseMapper.toResponse(warehouseRepository.save(warehouse));
    }

    @Override
    public WarehouseResponse deactivateWarehouse(Long tenantId, Long companyId, Long id) {
        Warehouse warehouse = requireWarehouse(tenantId, companyId, id);
        if (Boolean.FALSE.equals(warehouse.getIsActive())) {
            return warehouseMapper.toResponse(warehouse);
        }
        if (warehouseUsageChecker != null) {
            warehouseUsageChecker.findDeactivationBlockReason(tenantId, companyId, id)
                    .ifPresent(reason -> {
                        throw new WarehouseOperationException(reason);
                    });
        }
        if (branchRepository != null && warehouse.getBranchId() != null) {
            boolean isBranchDefault = branchRepository
                    .findByTenantIdAndCompanyIdAndId(tenantId, companyId, warehouse.getBranchId())
                    .map(b -> id.equals(b.getDefaultWarehouseId()))
                    .orElse(false);
            if (isBranchDefault) {
                throw new WarehouseOperationException(
                        "Warehouse " + warehouse.getCode()
                                + " is the default warehouse for its branch; assign another branch default first");
            }
        }
        try {
            warehouse.deactivate();
        } catch (IllegalStateException ex) {
            throw new WarehouseOperationException(ex.getMessage(), ex);
        }
        return warehouseMapper.toResponse(warehouseRepository.save(warehouse));
    }

    // ==================== Helpers ====================

    private Warehouse requireWarehouse(Long tenantId, Long companyId, Long id) {
        Warehouse warehouse = warehouseRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new WarehouseNotFoundException(
                        "Warehouse not found with ID: " + id));
        assertWarehouseBranchAccess(warehouse);
        return warehouse;
    }

    private void assertWarehouseBranchAccess(Warehouse warehouse) {
        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (warehouse.getBranchId() == null) {
            if (selectedBranch != null || (BranchContext.getScope() != null && !canAccessAllBranches())) {
                throw new UnauthorizedBranchAccessException(
                        "Warehouse " + warehouse.getId() + " is not assigned to the active branch");
            }
            return;
        }
        if (branchScopeGuard != null) {
            branchScopeGuard.assertEntityBranchAccess(warehouse.getBranchId());
            return;
        }
        if (selectedBranch != null && !selectedBranch.equals(warehouse.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Warehouse " + warehouse.getId() + " does not belong to branch " + selectedBranch);
        }
    }

    private Long resolveWritableWarehouseBranch(Long tenantId, Long companyId, Long requestedBranchId) {
        if (branchScopeGuard == null) {
            return requestedBranchId != null ? requestedBranchId : BranchContext.getBranchId();
        }
        BranchContext.BranchScope scope = BranchContext.getScope();
        if (branchScopeGuard.hasAllBranchAccess() || (scope != null && scope.allBranchesAllowed())) {
            Long branchId = requestedBranchId != null ? requestedBranchId : BranchContext.getBranchId();
            if (branchId != null) {
                branchScopeGuard.verifyBranchOwnership(tenantId, companyId, branchId);
            }
            return branchId;
        }
        if (scope != null) {
            return branchScopeGuard.resolveWritableBranch(requestedBranchId);
        }
        if (requestedBranchId != null) {
            branchScopeGuard.verifyBranchOwnership(tenantId, companyId, requestedBranchId);
            return requestedBranchId;
        }
        return branchScopeGuard.resolveWritableBranch(null);
    }

    private boolean canAccessAllBranches() {
        BranchContext.BranchScope scope = BranchContext.getScope();
        if (scope != null) {
            return scope.allBranchesAllowed();
        }
        return branchScopeGuard != null && branchScopeGuard.hasAllBranchAccess();
    }

    private void validateScope(Long tenantId, Long companyId) {
        if (tenantId == null || tenantId <= 0) {
            throw new IllegalArgumentException("Tenant ID must be a positive number");
        }
        if (companyId == null || companyId <= 0) {
            throw new IllegalArgumentException("Company ID must be a positive number");
        }
    }

    private String normalizeCode(String code) {
        return code == null ? null : code.trim().toUpperCase();
    }

    /**
     * Resolves the branch a read must be scoped to, failing closed when none is
     * selected so an unscoped request can never list other branches' warehouses.
     */
    private Long requireReadBranch() {
        Long branchId = BranchReadScope.resolveReadBranchId();
        if (branchId == null) {
            throw new MissingBranchContextException();
        }
        if (branchScopeGuard != null) {
            branchScopeGuard.assertBranchAccess(branchId);
        }
        return branchId;
    }
}
