package com.erp.platform.identity.interfaces.rest;


import com.erp.platform.identity.application.CurrentTenantProvider;
import com.erp.platform.identity.application.DepartmentService;
import com.erp.platform.identity.application.dto.CreateDepartmentRequest;
import com.erp.platform.identity.application.dto.DepartmentListResponse;
import com.erp.platform.identity.application.dto.DepartmentResponse;
import com.erp.platform.identity.application.dto.UpdateDepartmentRequest;
import com.erp.platform.identity.application.security.IdentityPermissions;
import com.erp.platform.security.annotation.RequiresPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;
import java.util.UUID;

/**
 * REST controller for department management.
 *
 * <p>Exposes a standard REST API for department CRUD operations, hierarchical
 * (parent/child) navigation, and lifecycle state transitions, following the
 * platform API standards:
 * <ul>
 *   <li>Versioned base path {@code /api/v1/identity/departments}</li>
 *   <li>Proper HTTP methods (GET, POST, PUT, PATCH, DELETE)</li>
 *   <li>Appropriate status codes (201 + Location on create, 204 on delete)</li>
 *   <li>Pagination and filtering on collection endpoints</li>
 *   <li>Tenant isolation via {@link TenantContext}</li>
 * </ul>
 *
 * @since 1.0.0
 */
@RestController
@RequestMapping("/api/v1/identity/departments")
@RequiredArgsConstructor
public class DepartmentController {

    private final DepartmentService departmentService;
    private final CurrentTenantProvider currentTenantProvider;

    /**
     * Creates a new department.
     *
     * @param request the department creation request
     * @return 201 Created with the created department and a {@code Location} header
     */
    @PostMapping
    @RequiresPermission(IdentityPermissions.DEPARTMENT_CREATE)
    public ResponseEntity<DepartmentResponse> createDepartment(
            @Valid @RequestBody CreateDepartmentRequest request,
            UriComponentsBuilder uriBuilder) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        DepartmentResponse response = departmentService.createDepartment(tenantId, request);
        return ResponseEntity
                .created(uriBuilder.path("/api/v1/identity/departments/{id}").buildAndExpand(response.departmentId()).toUri())
                .body(response);
    }

    /**
     * Lists all departments for the current tenant with pagination.
     *
     * @param pageable pagination and sorting parameters
     * @return 200 OK with a page of departments
     */
    @GetMapping
    @RequiresPermission(value = {IdentityPermissions.DEPARTMENT_VIEW, "DEPARTMENT_READ"}, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<Page<DepartmentListResponse>> listDepartments(Pageable pageable) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        Page<DepartmentListResponse> page = departmentService.listDepartments(tenantId, pageable);
        return ResponseEntity.ok(page);
    }

    /**
     * Gets a department by its business identifier.
     *
     * @param departmentId the department UUID
     * @return 200 OK with the department
     */
    @GetMapping("/{departmentId}")
    @RequiresPermission(value = {IdentityPermissions.DEPARTMENT_VIEW, "DEPARTMENT_READ"}, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<DepartmentResponse> getDepartmentById(@PathVariable UUID departmentId) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        DepartmentResponse response = departmentService.getDepartmentById(tenantId, departmentId);
        return ResponseEntity.ok(response);
    }

    /**
     * Gets a department by its unique code within a branch.
     *
     * @param branchId the branch ID
     * @param departmentCode the department code
     * @return 200 OK with the department
     */
    @GetMapping("/by-code")
    @RequiresPermission(value = {IdentityPermissions.DEPARTMENT_VIEW, "DEPARTMENT_READ"}, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<DepartmentResponse> getDepartmentByCode(
            @RequestParam Long branchId,
            @RequestParam String departmentCode) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        DepartmentResponse response = departmentService.getDepartmentByCode(tenantId, branchId, departmentCode);
        return ResponseEntity.ok(response);
    }

    /**
     * Lists all root departments (departments without a parent) for a branch.
     *
     * @param branchId the branch ID
     * @return 200 OK with the list of root departments
     */
    @GetMapping("/roots")
    @RequiresPermission(value = {IdentityPermissions.DEPARTMENT_VIEW, "DEPARTMENT_READ"}, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<List<DepartmentListResponse>> listRootDepartments(@RequestParam Long branchId) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        List<DepartmentListResponse> response = departmentService.listRootDepartments(tenantId, branchId);
        return ResponseEntity.ok(response);
    }

    /**
     * Lists all child departments of a given parent department.
     *
     * @param parentDepartmentId the parent department ID
     * @return 200 OK with the list of child departments
     */
    @GetMapping("/children")
    @RequiresPermission(value = {IdentityPermissions.DEPARTMENT_VIEW, "DEPARTMENT_READ"}, logical = RequiresPermission.LogicalOperator.OR)
    public ResponseEntity<List<DepartmentListResponse>> listChildDepartments(
            @RequestParam Long parentDepartmentId) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        List<DepartmentListResponse> response = departmentService.listChildDepartments(tenantId, parentDepartmentId);
        return ResponseEntity.ok(response);
    }

    /**
     * Fully updates a department.
     *
     * @param departmentId the department UUID
     * @param request the update request
     * @return 200 OK with the updated department
     */
    @PutMapping("/{departmentId}")
    @RequiresPermission(IdentityPermissions.DEPARTMENT_UPDATE)
    public ResponseEntity<DepartmentResponse> updateDepartment(
            @PathVariable UUID departmentId,
            @Valid @RequestBody UpdateDepartmentRequest request) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        DepartmentResponse response = departmentService.updateDepartment(tenantId, departmentId, request);
        return ResponseEntity.ok(response);
    }

    /**
     * Partially updates a department.
     *
     * @param departmentId the department UUID
     * @param request the partial update request
     * @return 200 OK with the updated department
     */
    @PatchMapping("/{departmentId}")
    @RequiresPermission(IdentityPermissions.DEPARTMENT_UPDATE)
    public ResponseEntity<DepartmentResponse> patchDepartment(
            @PathVariable UUID departmentId,
            @RequestBody UpdateDepartmentRequest request) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        DepartmentResponse response = departmentService.updateDepartment(tenantId, departmentId, request);
        return ResponseEntity.ok(response);
    }

    /**
     * Moves a department to a new parent (or to root when parent is null).
     *
     * @param departmentId the department UUID
     * @param newParentDepartmentId the new parent department ID, or null to make it a root department
     * @return 200 OK with the moved department
     */
    @PostMapping("/{departmentId}/move")
    @RequiresPermission(IdentityPermissions.DEPARTMENT_UPDATE)
    public ResponseEntity<DepartmentResponse> moveDepartment(
            @PathVariable UUID departmentId,
            @RequestParam(required = false) Long newParentDepartmentId) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        DepartmentResponse response = departmentService.moveDepartment(tenantId, departmentId, newParentDepartmentId);
        return ResponseEntity.ok(response);
    }

    /**
     * Activates a department (INACTIVE → ACTIVE).
     *
     * @param departmentId the department UUID
     * @return 200 OK with the activated department
     */
    @PostMapping("/{departmentId}/activate")
    @RequiresPermission(IdentityPermissions.DEPARTMENT_UPDATE)
    public ResponseEntity<DepartmentResponse> activateDepartment(@PathVariable UUID departmentId) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        DepartmentResponse response = departmentService.activateDepartment(tenantId, departmentId);
        return ResponseEntity.ok(response);
    }

    /**
     * Deactivates a department (ACTIVE → INACTIVE).
     *
     * @param departmentId the department UUID
     * @return 200 OK with the deactivated department
     */
    @PostMapping("/{departmentId}/deactivate")
    @RequiresPermission(IdentityPermissions.DEPARTMENT_UPDATE)
    public ResponseEntity<DepartmentResponse> deactivateDepartment(@PathVariable UUID departmentId) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        DepartmentResponse response = departmentService.deactivateDepartment(tenantId, departmentId);
        return ResponseEntity.ok(response);
    }

    /**
     * Deletes a department.
     *
     * @param departmentId the department UUID
     * @return 204 No Content
     */
    @DeleteMapping("/{departmentId}")
    @RequiresPermission(IdentityPermissions.DEPARTMENT_DELETE)
    public ResponseEntity<Void> deleteDepartment(@PathVariable UUID departmentId) {
        Long tenantId = currentTenantProvider.getCurrentTenantId();
        departmentService.deleteDepartment(tenantId, departmentId);
        return ResponseEntity.noContent().build();
    }

}
