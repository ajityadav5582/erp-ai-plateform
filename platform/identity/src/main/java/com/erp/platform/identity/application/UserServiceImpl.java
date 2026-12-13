package com.erp.platform.identity.application;

import com.erp.platform.identity.application.dto.BranchAssignmentRequest;
import com.erp.platform.identity.application.dto.CreateUserRequest;
import com.erp.platform.identity.application.dto.UpdateUserRequest;
import com.erp.platform.identity.application.dto.UserListResponse;
import com.erp.platform.identity.application.dto.UserResponse;
import com.erp.platform.identity.application.dto.UserRoleResponse;
import com.erp.platform.identity.application.mapper.UserMapper;
import com.erp.platform.identity.application.mapper.UserRoleMapper;
import com.erp.platform.identity.application.CurrentCompanyProvider;
import com.erp.platform.identity.domain.Role;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.BranchStatus;
import com.erp.platform.identity.domain.User;
import com.erp.platform.identity.domain.UserBranch;
import com.erp.platform.identity.domain.UserRole;
import com.erp.platform.identity.domain.UserStatus;
import com.erp.platform.identity.domain.exception.CannotActivateUserException;
import com.erp.platform.identity.domain.exception.CannotAssignInactiveBranchException;
import com.erp.platform.identity.domain.exception.CannotDeactivateUserException;
import com.erp.platform.identity.domain.exception.CannotDeleteUserException;
import com.erp.platform.identity.domain.exception.DuplicateEmailException;
import com.erp.platform.identity.domain.exception.UnauthorizedException;
import com.erp.platform.identity.domain.exception.UserNotFoundException;
import com.erp.platform.identity.infrastructure.persistence.RoleRepository;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserBranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserRepository;
import com.erp.platform.identity.infrastructure.persistence.UserRoleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Implementation of UserService.
 *
 * @since 1.0.0
 */

@Service
@Transactional
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final UserRoleRepository userRoleRepository;
    private final RoleRepository roleRepository;
    private final AuthorizationService authorizationService;
    private final UserRoleMapper userRoleMapper;
    private final UserBranchRepository userBranchRepository;
    private final BranchRepository branchRepository;
    private final CurrentCompanyProvider currentCompanyProvider;

    public UserServiceImpl(
            UserRepository userRepository,
            UserMapper userMapper,
            PasswordEncoder passwordEncoder,
            UserRoleRepository userRoleRepository,
            RoleRepository roleRepository,
            AuthorizationService authorizationService,
            UserRoleMapper userRoleMapper) {
        this(userRepository, userMapper, passwordEncoder, userRoleRepository, roleRepository,
                authorizationService, userRoleMapper, null, null, null);
    }

    @Autowired
    public UserServiceImpl(
            UserRepository userRepository,
            UserMapper userMapper,
            PasswordEncoder passwordEncoder,
            UserRoleRepository userRoleRepository,
            RoleRepository roleRepository,
            AuthorizationService authorizationService,
            UserRoleMapper userRoleMapper,
            UserBranchRepository userBranchRepository,
            BranchRepository branchRepository,
            CurrentCompanyProvider currentCompanyProvider) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.userRoleRepository = userRoleRepository;
        this.roleRepository = roleRepository;
        this.authorizationService = authorizationService;
        this.userRoleMapper = userRoleMapper;
        this.userBranchRepository = userBranchRepository;
        this.branchRepository = branchRepository;
        this.currentCompanyProvider = currentCompanyProvider;
    }

    @Override
    public UserResponse createUser(Long tenantId, CreateUserRequest request) {
        // Only SUPER_ADMIN or TENANT_ADMIN can create users
        authorizationService.requireAnyAdmin();

        // Check for duplicate email within tenant
        if (userRepository.existsByTenantIdAndEmail(tenantId, request.email())) {
            throw new DuplicateEmailException(
                "User with email '" + request.email() + "' already exists in this tenant"
            );
        }

        // Check for duplicate username within tenant
        if (userRepository.existsByTenantIdAndUsername(tenantId, request.username())) {
            throw new DuplicateEmailException(
                "User with username '" + request.username() + "' already exists in this tenant"
            );
        }

        String rawPassword = (request.password() != null && !request.password().isBlank())
                ? request.password()
                : "UserPassword123!";
        String passwordHash = passwordEncoder.encode(rawPassword);

        // Resolve and validate the requested branch assignments before creating
        // the user, so invalid or cross-company branches fail the whole request.
        BranchAssignmentResolution branchResolution = resolveBranchAssignments(tenantId, request);

        // Create user entity with password hash
        User user = userMapper.toEntity(request, tenantId, passwordHash);

        if (branchResolution != null) {
            if (branchResolution.primaryBranchId() != null) {
                user.updateBranch(branchResolution.primaryBranchId());
            }
            if (branchResolution.companyId() != null) {
                user.updateCompany(branchResolution.companyId());
            }
        }

        // Auto activate user created by admin if needed
        user.activate(Instant.now());

        // Save user
        User savedUser = userRepository.save(user);

        // Assign roles (from request or default)
        List<UserRoleResponse> assignedRoles = new ArrayList<>();
        Role primaryRole = null;

        if (request.roleIds() != null && !request.roleIds().isEmpty()) {
            for (Long roleId : request.roleIds()) {
                Role role = roleRepository.findByIdAndTenantIdOrGlobalSystem(roleId, tenantId)
                    .orElseThrow(() -> new IllegalArgumentException("Role not found with ID: " + roleId));
                if (primaryRole == null) {
                    primaryRole = role;
                }
                UserRole userRole = UserRole.assign(
                        savedUser.getId(),
                        role.getId(),
                        savedUser.getTenantId(),
                        "system",
                        Instant.now(),
                        null,
                        primaryRole == role
                );
                userRoleRepository.save(userRole);
                assignedRoles.add(userRoleMapper.toResponse(userRole, role));
            }
        } else {
            // Default role assignment
            List<Role> tenantRoles = roleRepository.findByTenantId(tenantId, Pageable.unpaged()).getContent();
            if (!tenantRoles.isEmpty()) {
                Role defaultRole = tenantRoles.stream()
                        .filter(r -> "EMPLOYEE".equalsIgnoreCase(r.getRoleCode()))
                        .findFirst()
                        .orElse(tenantRoles.get(0));
                primaryRole = defaultRole;
                UserRole userRole = UserRole.assign(
                        savedUser.getId(),
                        defaultRole.getId(),
                        savedUser.getTenantId(),
                        "system",
                        Instant.now(),
                        null,
                        true
                );
                userRoleRepository.save(userRole);
                assignedRoles.add(userRoleMapper.toResponse(userRole, defaultRole));
            }
        }

        // Persist branch assignments in the existing user_branches table.
        if (branchResolution != null && !branchResolution.assignments().isEmpty()
                && userBranchRepository != null && branchRepository != null) {
            Long companyId = branchResolution.companyId();
            Instant assignedAt = Instant.now();
            for (BranchAssignmentRequest assignment : branchResolution.assignments()) {
                Long assignmentCompanyId = branchResolution.companyId();
                boolean alreadyAssigned = (assignmentCompanyId != null
                        ? userBranchRepository.existsByTenantIdAndCompanyIdAndUserIdAndBranchId(
                                tenantId, assignmentCompanyId, savedUser.getId(), assignment.branchId())
                        : userBranchRepository.existsByTenantIdAndUserIdAndBranchId(
                                tenantId, savedUser.getId(), assignment.branchId()));
                if (alreadyAssigned) {
                    throw new IllegalArgumentException(
                            "Branch is already assigned to user: " + assignment.branchId());
                }
                UserBranch userBranch = UserBranch.assign(
                        UUID.randomUUID(),
                        savedUser.getId(),
                        assignment.branchId(),
                        tenantId,
                        companyId,
                        "system",
                        assignedAt,
                        assignment.isPrimary()
                );
                userBranchRepository.save(userBranch);
            }
        }

        return userMapper.toResponse(savedUser, primaryRole, assignedRoles);
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserById(Long tenantId, Long userId) {
        User user = userRepository.findByIdAndTenantId(userId, tenantId)
            .orElseThrow(() -> new UserNotFoundException(
                "User not found with ID: " + userId
            ));

        Role role = findRoleForUser(userId, tenantId);
        List<UserRoleResponse> userRoles = getUserRolesForResponse(userId, tenantId);
        return userMapper.toResponse(user, role, userRoles);
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserByEmail(Long tenantId, String email) {
        User user = userRepository.findByTenantIdAndEmail(tenantId, email)
            .orElseThrow(() -> new UserNotFoundException(
                "User not found with email: " + email
            ));

        Role role = findRoleForUser(user.getId(), tenantId);
        List<UserRoleResponse> userRoles = getUserRolesForResponse(user.getId(), tenantId);
        return userMapper.toResponse(user, role, userRoles);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<UserListResponse> listUsers(Long tenantId, String search, UserStatus status, Pageable pageable) {
        String cleanSearch = (search != null && !search.isBlank()) ? search.trim() : null;
        if (cleanSearch == null && status == null) {
            return userRepository.findByTenantId(tenantId, pageable)
                .map(u -> userMapper.toListResponse(u, findRoleForUser(u.getId(), tenantId), getUserRolesForResponse(u.getId(), tenantId)));
        }
        if (cleanSearch == null) {
            return userRepository.findByTenantIdAndStatus(tenantId, status, pageable)
                .map(u -> userMapper.toListResponse(u, findRoleForUser(u.getId(), tenantId), getUserRolesForResponse(u.getId(), tenantId)));
        }
        return userRepository.findByTenantIdAndSearchAndStatus(tenantId, cleanSearch, status, pageable)
            .map(u -> userMapper.toListResponse(u, findRoleForUser(u.getId(), tenantId), getUserRolesForResponse(u.getId(), tenantId)));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<UserListResponse> listUsers(Long tenantId, Pageable pageable) {
        return listUsers(tenantId, null, null, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<UserListResponse> listUsersByBranch(Long tenantId, Long branchId, Pageable pageable) {
        return userRepository.findByTenantIdAndBranchId(tenantId, branchId, pageable)
            .map(u -> userMapper.toListResponse(u, findRoleForUser(u.getId(), tenantId), getUserRolesForResponse(u.getId(), tenantId)));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<UserListResponse> listUsersByDepartment(Long tenantId, Long departmentId, Pageable pageable) {
        return userRepository.findByTenantIdAndDepartmentId(tenantId, departmentId, pageable)
            .map(u -> userMapper.toListResponse(u, findRoleForUser(u.getId(), tenantId), getUserRolesForResponse(u.getId(), tenantId)));
    }

    @Override
    public UserResponse updateUser(Long tenantId, Long userId, UpdateUserRequest request) {
        // Only SUPER_ADMIN or TENANT_ADMIN can update users
        authorizationService.requireAnyAdmin();

        User user = userRepository.findByIdAndTenantId(userId, tenantId)
            .orElseThrow(() -> new UserNotFoundException(
                "User not found with ID: " + userId
            ));

        // Check for duplicate email if email is being changed
        if (request.email() != null && !request.email().equals(user.getEmail())) {
            if (userRepository.existsByTenantIdAndEmail(tenantId, request.email())) {
                throw new DuplicateEmailException(
                    "User with email '" + request.email() + "' already exists in this tenant"
                );
            }
        }

        // Update user fields
        if (request.email() != null) {
            user.updateEmail(request.email());
        }
        if (request.firstName() != null) {
            user.updateFirstName(request.firstName());
        }
        if (request.lastName() != null) {
            user.updateLastName(request.lastName());
        }
        if (request.phoneNumber() != null) {
            user.updatePhoneNumber(request.phoneNumber());
        }
        if (request.profileImageUrl() != null) {
            user.updateProfileImageUrl(request.profileImageUrl());
        }
        if (request.branchId() != null) {
            user.updateBranch(request.branchId());
        }
        if (request.departmentId() != null) {
            user.updateDepartment(request.departmentId());
        }

        if (request.branchAssignments() != null) {
            synchronizeUserBranches(tenantId, userId, user, request.branchAssignments());
        }

        User updatedUser = userRepository.save(user);

        // Update roles if roleIds is provided
        if (request.roleIds() != null && !request.roleIds().isEmpty()) {
            // Delete existing roles
            userRoleRepository.deleteByUserIdAndTenantId(userId, tenantId);
            userRoleRepository.flush();

            // Assign new roles
            List<UserRoleResponse> assignedRoles = new ArrayList<>();
            Role primaryRole = null;

            for (Long roleId : request.roleIds()) {
                Role role = roleRepository.findByIdAndTenantIdOrGlobalSystem(roleId, tenantId)
                    .orElseThrow(() -> new IllegalArgumentException("Role not found with ID: " + roleId));
                if (primaryRole == null) {
                    primaryRole = role;
                }
                UserRole userRole = UserRole.assign(
                    updatedUser.getId(),
                    role.getId(),
                    updatedUser.getTenantId(),
                    "system",
                    Instant.now(),
                    null,
                    primaryRole == role
                );
                userRoleRepository.save(userRole);
                assignedRoles.add(userRoleMapper.toResponse(userRole, role));
            }

            return userMapper.toResponse(updatedUser, primaryRole, assignedRoles);
        }

        Role currentRole = findRoleForUser(userId, tenantId);
        List<UserRoleResponse> userRoles = getUserRolesForResponse(userId, tenantId);
        return userMapper.toResponse(updatedUser, currentRole, userRoles);
    }

    @Override
    public UserResponse activateUser(Long tenantId, Long userId) {
        // Only SUPER_ADMIN or TENANT_ADMIN can activate users
        authorizationService.requireAnyAdmin();

        User user = userRepository.findByIdAndTenantId(userId, tenantId)
            .orElseThrow(() -> new UserNotFoundException(
                "User not found with ID: " + userId
            ));

        try {
            user.activate(Instant.now());
        } catch (IllegalStateException e) {
            throw new CannotActivateUserException(e.getMessage());
        }

        User activatedUser = userRepository.save(user);

        Role role = findRoleForUser(activatedUser.getId(), tenantId);
        List<UserRoleResponse> userRoles = getUserRolesForResponse(activatedUser.getId(), tenantId);
        return userMapper.toResponse(activatedUser, role, userRoles);
    }

    @Override
    public UserResponse deactivateUser(Long tenantId, Long userId) {
        // Only SUPER_ADMIN or TENANT_ADMIN can deactivate users
        authorizationService.requireAnyAdmin();

        User user = userRepository.findByIdAndTenantId(userId, tenantId)
            .orElseThrow(() -> new UserNotFoundException(
                "User not found with ID: " + userId
            ));

        try {
            user.deactivate(Instant.now());
        } catch (IllegalStateException e) {
            throw new CannotDeactivateUserException(e.getMessage());
        }

        User deactivatedUser = userRepository.save(user);

        Role role = findRoleForUser(deactivatedUser.getId(), tenantId);
        List<UserRoleResponse> userRoles = getUserRolesForResponse(deactivatedUser.getId(), tenantId);
        return userMapper.toResponse(deactivatedUser, role, userRoles);
    }

    @Override
    public void deleteUser(Long tenantId, Long userId) {
        // Only SUPER_ADMIN or TENANT_ADMIN can delete users
        authorizationService.requireAnyAdmin();

        User user = userRepository.findByIdAndTenantId(userId, tenantId)
            .orElseThrow(() -> new UserNotFoundException(
                "User not found with ID: " + userId
            ));

        try {
            user.archive(Instant.now());
        } catch (IllegalStateException e) {
            throw new CannotDeleteUserException(e.getMessage());
        }

        userRepository.save(user);
    }

    private record BranchAssignmentResolution(Long companyId, Long primaryBranchId,
                                             List<BranchAssignmentRequest> assignments) {
    }

    private BranchAssignmentResolution resolveBranchAssignments(Long tenantId, CreateUserRequest request) {
        if (branchRepository == null || userBranchRepository == null || currentCompanyProvider == null) {
            // Backward-compatible path when optional dependencies are not available.
            if (request.branchId() != null) {
                return new BranchAssignmentResolution(null, request.branchId(),
                        List.of(new BranchAssignmentRequest(request.branchId(), true)));
            }
            return null;
        }

        List<BranchAssignmentRequest> assignments = new ArrayList<>();
        List<BranchAssignmentRequest> raw = request.branchAssignments();
        if (raw != null && !raw.isEmpty()) {
            for (BranchAssignmentRequest item : raw) {
                if (item == null || item.branchId() == null) {
                    throw new IllegalArgumentException("Branch ID is required for a branch assignment");
                }
                assignments.add(item);
            }
        } else if (request.branchId() != null) {
            assignments.add(new BranchAssignmentRequest(request.branchId(), true));
        }

        if (assignments.isEmpty()) {
            Long companyId = currentCompanyProvider.getCurrentCompanyIdOrNull();
            if (companyId == null) {
                // No company context to resolve a default branch from; keep legacy behaviour.
                return new BranchAssignmentResolution(null, null, List.of());
            }
            // Default every user to the company's head-office branch so no user is left
            // branch-less (a branch-less user cannot access any branch-scoped data).
            Branch headOffice = branchRepository
                    .findByTenantIdAndCompanyIdAndIsHeadOfficeTrue(tenantId, companyId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "No default branch (head office) exists for the company; a branch assignment is required"));
            if (headOffice.getStatus() == BranchStatus.INACTIVE) {
                throw new CannotAssignInactiveBranchException(
                        "Head office branch " + headOffice.getId() + " is inactive and cannot be assigned");
            }
            return new BranchAssignmentResolution(companyId, headOffice.getId(),
                    List.of(new BranchAssignmentRequest(headOffice.getId(), true)));
        }

        // Prevent duplicate branch assignments in the same request.
        Set<Long> uniqueBranchIds = new java.util.HashSet<>();
        for (BranchAssignmentRequest assignment : assignments) {
            if (!uniqueBranchIds.add(assignment.branchId())) {
                throw new IllegalArgumentException("Duplicate branch assignment: " + assignment.branchId());
            }
        }

        long primaryCount = assignments.stream().filter(item -> Boolean.TRUE.equals(item.isPrimary())).count();
        if (primaryCount != 1) {
            throw new IllegalArgumentException("Exactly one primary branch is required");
        }
        Long primaryBranchId = assignments.stream()
                .filter(item -> Boolean.TRUE.equals(item.isPrimary()))
                .findFirst()
                .map(BranchAssignmentRequest::branchId)
                .orElse(null);

        Long requestedCompanyId = currentCompanyProvider.getCurrentCompanyIdOrNull();
        Long resolvedCompanyId = requestedCompanyId;
        List<Branch> validatedBranches = new ArrayList<>();
        for (BranchAssignmentRequest assignment : assignments) {
            Branch branch;
            if (requestedCompanyId != null) {
                branch = branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, requestedCompanyId, assignment.branchId())
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Branch not found or not in the selected company: " + assignment.branchId()));
            } else {
                branch = branchRepository.findByTenantIdAndId(tenantId, assignment.branchId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Branch not found for tenant: " + assignment.branchId()));
            }
            if (branch.getStatus() == BranchStatus.INACTIVE) {
                throw new CannotAssignInactiveBranchException(
                        "Branch " + assignment.branchId() + " is inactive and cannot be assigned");
            }
            if (resolvedCompanyId == null) {
                resolvedCompanyId = branch.getCompanyId();
            } else if (!resolvedCompanyId.equals(branch.getCompanyId())) {
                throw new IllegalArgumentException("All assigned branches must belong to the same company");
            }
            validatedBranches.add(branch);
        }

        return new BranchAssignmentResolution(resolvedCompanyId, primaryBranchId, assignments);
    }

    private void synchronizeUserBranches(Long tenantId, Long userId, User user, List<BranchAssignmentRequest> rawAssignments) {
        if (userBranchRepository == null || branchRepository == null || currentCompanyProvider == null) {
            return;
        }

        List<BranchAssignmentRequest> requested = new ArrayList<>();
        if (rawAssignments != null) {
            for (BranchAssignmentRequest item : rawAssignments) {
                if (item == null || item.branchId() == null) {
                    throw new IllegalArgumentException("Branch ID is required for a branch assignment");
                }
                requested.add(item);
            }
        }

        Set<Long> uniqueBranchIds = new java.util.HashSet<>();
        for (BranchAssignmentRequest assignment : requested) {
            if (!uniqueBranchIds.add(assignment.branchId())) {
                throw new IllegalArgumentException("Duplicate branch assignment: " + assignment.branchId());
            }
        }

        if (!requested.isEmpty()) {
            long primaryCount = requested.stream().filter(item -> Boolean.TRUE.equals(item.isPrimary())).count();
            if (primaryCount != 1) {
                throw new IllegalArgumentException("Exactly one primary branch is required");
            }
        }

        Long companyId = currentCompanyProvider.getCurrentCompanyIdOrNull();
        if (companyId == null) {
            companyId = user.getCompanyId();
        }

        Set<Long> requestedIds = requested.stream()
                .map(BranchAssignmentRequest::branchId)
                .collect(Collectors.toSet());

        for (BranchAssignmentRequest assignment : requested) {
            Branch branch;
            if (companyId != null) {
                branch = branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, assignment.branchId())
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Branch not found or not in the selected company: " + assignment.branchId()));
            } else {
                branch = branchRepository.findByTenantIdAndId(tenantId, assignment.branchId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Branch not found for tenant: " + assignment.branchId()));
            }
            if (branch.getStatus() == BranchStatus.INACTIVE) {
                throw new CannotAssignInactiveBranchException(
                        "Branch " + assignment.branchId() + " is inactive and cannot be assigned");
            }
            if (companyId == null) {
                companyId = branch.getCompanyId();
            } else if (!companyId.equals(branch.getCompanyId())) {
                throw new IllegalArgumentException("All assigned branches must belong to the same company");
            }
        }

        final Long scopedCompanyId = companyId;
        List<UserBranch> existingCompany = userBranchRepository.findByTenantIdAndUserId(tenantId, userId).stream()
                .filter(assignment -> scopedCompanyId == null || assignment.getCompanyId() == null
                        || scopedCompanyId.equals(assignment.getCompanyId()))
                .collect(Collectors.toList());

        Map<Long, UserBranch> existingByBranch = existingCompany.stream()
                .collect(Collectors.toMap(UserBranch::getBranchId, assignment -> assignment, (left, right) -> left));

        Long requestedPrimary = requested.stream()
                .filter(item -> Boolean.TRUE.equals(item.isPrimary()))
                .findFirst()
                .map(BranchAssignmentRequest::branchId)
                .orElse(null);

        // Clear any existing primary designation first so a deferred insert cannot
        // violate the partial unique index on (tenant, company, user) where is_primary.
        for (UserBranch existing : existingCompany) {
            if (existing.isPrimary() && (requestedPrimary == null
                    || !requestedPrimary.equals(existing.getBranchId()))) {
                existing.removePrimaryDesignation();
                userBranchRepository.save(existing);
            }
        }
        userBranchRepository.flush();

        for (UserBranch existing : existingCompany) {
            if (!requestedIds.contains(existing.getBranchId())) {
                userBranchRepository.delete(existing);
            }
        }
        userBranchRepository.flush();

        for (UserBranch existing : existingCompany) {
            if (requestedIds.contains(existing.getBranchId())) {
                boolean shouldBePrimary = requestedPrimary != null
                        && requestedPrimary.equals(existing.getBranchId());
                if (companyId != null && existing.getCompanyId() == null) {
                    existing.updateCompany(companyId);
                }
                if (existing.isPrimary() != shouldBePrimary) {
                    if (shouldBePrimary) {
                        existing.setAsPrimary();
                    } else {
                        existing.removePrimaryDesignation();
                    }
                    userBranchRepository.save(existing);
                } else if (companyId != null && existing.getCompanyId() == null) {
                    userBranchRepository.save(existing);
                }
            }
        }

        Instant assignedAt = Instant.now();
        for (BranchAssignmentRequest assignment : requested) {
            if (!existingByBranch.containsKey(assignment.branchId())) {
                if (companyId != null && userBranchRepository.existsByTenantIdAndCompanyIdAndUserIdAndBranchId(
                        tenantId, companyId, userId, assignment.branchId())) {
                    throw new IllegalArgumentException("Branch is already assigned to user: " + assignment.branchId());
                }
                if (userBranchRepository.existsByTenantIdAndUserIdAndBranchId(tenantId, userId, assignment.branchId())) {
                    throw new IllegalArgumentException("Branch is already assigned to user: " + assignment.branchId());
                }
                UserBranch userBranch = UserBranch.assign(
                        UUID.randomUUID(),
                        userId,
                        assignment.branchId(),
                        tenantId,
                        companyId,
                        "system",
                        assignedAt,
                        assignment.isPrimary()
                );
                userBranchRepository.save(userBranch);
            }
        }

        if (requestedPrimary != null) {
            user.updateBranch(requestedPrimary);
        } else if (requested.isEmpty()) {
            user.updateBranch(null);
        }
        if (companyId != null) {
            user.updateCompany(companyId);
        }
    }

    private Role findRoleForUser(Long userId, Long tenantId) {
        if (userId == null) {
            return null;
        }
        List<UserRole> activeUserRoles = userRoleRepository.findActiveByUserIdAndTenantId(
                userId, tenantId, LocalDateTime.now());
        List<UserRole> userRoles = activeUserRoles.isEmpty()
                ? userRoleRepository.findByUserIdAndTenantId(userId, tenantId)
                : activeUserRoles;
        if (!userRoles.isEmpty()) {
            // Find primary role first
            Optional<UserRole> primaryRole = userRoles.stream()
                    .filter(UserRole::isPrimaryRole)
                    .findFirst();
            Long roleId = primaryRole.map(UserRole::getRoleId)
                    .orElseGet(() -> userRoles.get(0).getRoleId());
            return roleRepository.findByIdAndTenantIdOrGlobalSystem(roleId, tenantId).orElse(null);
        }
        return null;
    }

    private List<UserRoleResponse> getUserRolesForResponse(Long userId, Long tenantId) {
        if (userId == null) {
            return List.of();
        }
        List<UserRole> userRoles = userRoleRepository.findByUserIdAndTenantId(userId, tenantId);
        return userRoles.stream()
                .map(userRole -> {
                    Role role = roleRepository.findByIdAndTenantIdOrGlobalSystem(userRole.getRoleId(), tenantId).orElse(null);
                    return userRoleMapper.toResponse(userRole, role);
                })
                .toList();
    }
}
