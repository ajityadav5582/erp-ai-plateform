package com.erp.platform.identity.application;

import com.erp.platform.identity.application.dto.BranchAssignmentRequest;
import com.erp.platform.identity.application.dto.CreateUserRequest;
import com.erp.platform.identity.application.dto.UpdateUserRequest;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.User;
import com.erp.platform.identity.domain.UserStatus;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserBranchRepository;
import com.erp.platform.identity.application.mapper.UserMapper;
import com.erp.platform.identity.application.mapper.UserRoleMapper;
import com.erp.platform.identity.infrastructure.persistence.RoleRepository;
import com.erp.platform.identity.infrastructure.persistence.UserRepository;
import com.erp.platform.identity.infrastructure.persistence.UserRoleRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserServiceImplTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private UserMapper userMapper;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private UserRoleRepository userRoleRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private AuthorizationService authorizationService;
    @Mock
    private UserRoleMapper userRoleMapper;
    @Mock
    private UserBranchRepository userBranchRepository;
    @Mock
    private BranchRepository branchRepository;
    @Mock
    private CurrentCompanyProvider currentCompanyProvider;

    @InjectMocks
    private UserServiceImpl userService;

    private User newUser(Long tenantId) {
        User user = User.create(tenantId, "john", "john@example.com", "hash", "John", "Doe",
                null, null, null, null, null);
        ReflectionTestUtils.setField(user, "id", 10L);
        return user;
    }

    private Branch newBranch(Long tenantId, Long companyId, Long id, String code) {
        Branch branch = Branch.create(tenantId, companyId, code, code + " Branch");
        ReflectionTestUtils.setField(branch, "id", id);
        return branch;
    }

    @Test
    @DisplayName("createUser persists a single primary branch assignment")
    void createUserSingleBranchAssignment() {
        Long tenantId = 1L;
        Long companyId = 100L;
        User user = newUser(tenantId);

        when(currentCompanyProvider.getCurrentCompanyIdOrNull()).thenReturn(companyId);
        when(passwordEncoder.encode(any())).thenReturn("hash");
        when(userRepository.existsByTenantIdAndEmail(tenantId, "john@example.com")).thenReturn(false);
        when(userRepository.existsByTenantIdAndUsername(tenantId, "john")).thenReturn(false);
        when(userMapper.toEntity(any(), any(), any())).thenReturn(user);
        when(userRepository.save(any())).thenReturn(user);
        when(roleRepository.findByTenantId(tenantId, Pageable.unpaged())).thenReturn(Page.empty());
        when(userBranchRepository.existsByTenantIdAndUserIdAndBranchId(tenantId, 10L, 1L)).thenReturn(false);

        Branch branch = newBranch(tenantId, companyId, 1L, "HO");
        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 1L))
                .thenReturn(Optional.of(branch));

        CreateUserRequest request = new CreateUserRequest(
                "john", "john@example.com", "John", "Doe", null, null, null, null,
                null, null, List.of(new BranchAssignmentRequest(1L, true)));

        userService.createUser(tenantId, request);

        assertThat(user.getBranchId()).isEqualTo(1L);
        assertThat(user.getCompanyId()).isEqualTo(companyId);

        ArgumentCaptor<com.erp.platform.identity.domain.UserBranch> captor =
                ArgumentCaptor.forClass(com.erp.platform.identity.domain.UserBranch.class);
        verify(userBranchRepository).save(captor.capture());
        assertThat(captor.getValue().getBranchId()).isEqualTo(1L);
        assertThat(captor.getValue().isPrimary()).isTrue();
    }

    @Test
    @DisplayName("createUser defaults to the company head office when no branch is provided")
    void createUserDefaultsToHeadOfficeWhenNoBranchProvided() {
        Long tenantId = 1L;
        Long companyId = 100L;
        User user = newUser(tenantId);

        when(currentCompanyProvider.getCurrentCompanyIdOrNull()).thenReturn(companyId);
        when(passwordEncoder.encode(any())).thenReturn("hash");
        when(userRepository.existsByTenantIdAndEmail(tenantId, "john@example.com")).thenReturn(false);
        when(userRepository.existsByTenantIdAndUsername(tenantId, "john")).thenReturn(false);
        when(userMapper.toEntity(any(), any(), any())).thenReturn(user);
        when(userRepository.save(any())).thenReturn(user);
        when(roleRepository.findByTenantId(tenantId, Pageable.unpaged())).thenReturn(Page.empty());
        when(userBranchRepository.existsByTenantIdAndCompanyIdAndUserIdAndBranchId(any(), any(), any(), any()))
                .thenReturn(false);

        Branch headOffice = newBranch(tenantId, companyId, 7L, "HO");
        headOffice.markAsHeadOffice();
        when(branchRepository.findByTenantIdAndCompanyIdAndIsHeadOfficeTrue(tenantId, companyId))
                .thenReturn(Optional.of(headOffice));

        // No branchId and no branchAssignments -> must default to head office.
        CreateUserRequest request = new CreateUserRequest(
                "john", "john@example.com", "John", "Doe", null, null, null, null,
                null, null, null);

        userService.createUser(tenantId, request);

        assertThat(user.getBranchId()).isEqualTo(7L);
        assertThat(user.getCompanyId()).isEqualTo(companyId);

        ArgumentCaptor<com.erp.platform.identity.domain.UserBranch> captor =
                ArgumentCaptor.forClass(com.erp.platform.identity.domain.UserBranch.class);
        verify(userBranchRepository).save(captor.capture());
        assertThat(captor.getValue().getBranchId()).isEqualTo(7L);
        assertThat(captor.getValue().isPrimary()).isTrue();
    }

    @Test
    @DisplayName("createUser rejects an INACTIVE branch assignment")
    void createUserInactiveBranchRejected() {
        Long tenantId = 1L;
        Long companyId = 100L;
        User user = newUser(tenantId);

        when(currentCompanyProvider.getCurrentCompanyIdOrNull()).thenReturn(companyId);
        when(passwordEncoder.encode(any())).thenReturn("hash");
        when(userRepository.existsByTenantIdAndEmail(tenantId, "john@example.com")).thenReturn(false);
        when(userRepository.existsByTenantIdAndUsername(tenantId, "john")).thenReturn(false);
        when(userMapper.toEntity(any(), any(), any())).thenReturn(user);
        when(userRepository.save(any())).thenReturn(user);
        when(roleRepository.findByTenantId(tenantId, Pageable.unpaged())).thenReturn(Page.empty());

        Branch inactive = newBranch(tenantId, companyId, 1L, "HO");
        inactive.deactivate();
        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 1L))
                .thenReturn(Optional.of(inactive));

        CreateUserRequest request = new CreateUserRequest(
                "john", "john@example.com", "John", "Doe", null, null, null, null,
                null, null, List.of(new BranchAssignmentRequest(1L, true)));

        assertThatThrownBy(() -> userService.createUser(tenantId, request))
                .isInstanceOf(com.erp.platform.identity.domain.exception.CannotAssignInactiveBranchException.class);
    }

    @Test
    @DisplayName("createUser persists multiple branch assignments with one primary")
    void createUserMultipleBranchAssignments() {
        Long tenantId = 1L;
        Long companyId = 100L;
        User user = newUser(tenantId);

        when(currentCompanyProvider.getCurrentCompanyIdOrNull()).thenReturn(companyId);
        when(passwordEncoder.encode(any())).thenReturn("hash");
        when(userRepository.existsByTenantIdAndEmail(tenantId, "john@example.com")).thenReturn(false);
        when(userRepository.existsByTenantIdAndUsername(tenantId, "john")).thenReturn(false);
        when(userMapper.toEntity(any(), any(), any())).thenReturn(user);
        when(userRepository.save(any())).thenReturn(user);
        when(roleRepository.findByTenantId(tenantId, Pageable.unpaged())).thenReturn(Page.empty());
        when(userBranchRepository.existsByTenantIdAndUserIdAndBranchId(any(), any(), any())).thenReturn(false);

        Branch b1 = newBranch(tenantId, companyId, 1L, "HO");
        Branch b2 = newBranch(tenantId, companyId, 2L, "BR2");
        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 1L)).thenReturn(Optional.of(b1));
        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 2L)).thenReturn(Optional.of(b2));

        CreateUserRequest request = new CreateUserRequest(
                "john", "john@example.com", "John", "Doe", null, null, null, null,
                null, null, List.of(
                        new BranchAssignmentRequest(1L, true),
                        new BranchAssignmentRequest(2L, false)));

        userService.createUser(tenantId, request);

        verify(userBranchRepository, org.mockito.Mockito.times(2)).save(any());
    }

    @Test
    @DisplayName("createUser rejects cross-company branch")
    void createUserRejectsCrossCompanyBranch() {
        Long tenantId = 1L;
        Long companyId = 100L;

        when(currentCompanyProvider.getCurrentCompanyIdOrNull()).thenReturn(companyId);
        when(passwordEncoder.encode(any())).thenReturn("hash");
        when(userRepository.existsByTenantIdAndEmail(tenantId, "john@example.com")).thenReturn(false);
        when(userRepository.existsByTenantIdAndUsername(tenantId, "john")).thenReturn(false);

        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 999L))
                .thenReturn(Optional.empty());

        CreateUserRequest request = new CreateUserRequest(
                "john", "john@example.com", "John", "Doe", null, null, null, null,
                null, null, List.of(new BranchAssignmentRequest(999L, true)));

        assertThatThrownBy(() -> userService.createUser(tenantId, request))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("createUser rejects missing primary branch")
    void createUserRejectsMissingPrimary() {
        Long tenantId = 1L;
        Long companyId = 100L;

        when(currentCompanyProvider.getCurrentCompanyIdOrNull()).thenReturn(companyId);
        when(passwordEncoder.encode(any())).thenReturn("hash");
        when(userRepository.existsByTenantIdAndEmail(tenantId, "john@example.com")).thenReturn(false);
        when(userRepository.existsByTenantIdAndUsername(tenantId, "john")).thenReturn(false);

        CreateUserRequest request = new CreateUserRequest(
                "john", "john@example.com", "John", "Doe", null, null, null, null,
                null, null, List.of(
                        new BranchAssignmentRequest(1L, false),
                        new BranchAssignmentRequest(2L, false)));

        assertThatThrownBy(() -> userService.createUser(tenantId, request))
                .isInstanceOf(IllegalArgumentException.class);
    }


    @Test
    @DisplayName("updateUser changes primary branch without removing other assignments")
    void updateUserChangesPrimaryBranch() {
        Long tenantId = 1L;
        Long companyId = 100L;
        Long userId = 10L;
        User user = newUser(tenantId);
        ReflectionTestUtils.setField(user, "id", userId);

        when(currentCompanyProvider.getCurrentCompanyIdOrNull()).thenReturn(companyId);
        when(userRepository.findByIdAndTenantId(userId, tenantId)).thenReturn(Optional.of(user));
        when(userRepository.save(any())).thenReturn(user);
        when(userBranchRepository.findByTenantIdAndUserId(tenantId, userId))
                .thenReturn(List.of(
                        existingAssignment(tenantId, companyId, userId, 1L, true),
                        existingAssignment(tenantId, companyId, userId, 2L, false)));

        Branch b1 = newBranch(tenantId, companyId, 1L, "HO");
        Branch b2 = newBranch(tenantId, companyId, 2L, "BR2");
        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 1L)).thenReturn(Optional.of(b1));
        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 2L)).thenReturn(Optional.of(b2));

        UpdateUserRequest request = new UpdateUserRequest(
                null, null, null, null, null, null, null, null,
                List.of(new BranchAssignmentRequest(1L, false),
                        new BranchAssignmentRequest(2L, true)));

        userService.updateUser(tenantId, userId, request);

        verify(userBranchRepository).save(org.mockito.Mockito.argThat((com.erp.platform.identity.domain.UserBranch ub) ->
                ub.getBranchId().equals(1L) && !ub.isPrimary()));
        verify(userBranchRepository).save(org.mockito.Mockito.argThat((com.erp.platform.identity.domain.UserBranch ub) ->
                ub.getBranchId().equals(2L) && ub.isPrimary()));
        assertThat(user.getBranchId()).isEqualTo(2L);
    }

    @Test
    @DisplayName("updateUser adds a newly selected branch")
    void updateUserAddsBranch() {
        Long tenantId = 1L;
        Long companyId = 100L;
        Long userId = 10L;
        User user = newUser(tenantId);
        ReflectionTestUtils.setField(user, "id", userId);

        when(currentCompanyProvider.getCurrentCompanyIdOrNull()).thenReturn(companyId);
        when(userRepository.findByIdAndTenantId(userId, tenantId)).thenReturn(Optional.of(user));
        when(userRepository.save(any())).thenReturn(user);
        when(userBranchRepository.findByTenantIdAndUserId(tenantId, userId))
                .thenReturn(List.of(existingAssignment(tenantId, companyId, userId, 1L, true)));
        when(userBranchRepository.existsByTenantIdAndUserIdAndBranchId(tenantId, userId, 2L)).thenReturn(false);

        Branch b2 = newBranch(tenantId, companyId, 2L, "BR2");
        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 2L)).thenReturn(Optional.of(b2));
        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 1L))
                .thenReturn(Optional.of(newBranch(tenantId, companyId, 1L, "HO")));

        UpdateUserRequest request = new UpdateUserRequest(
                null, null, null, null, null, null, null, null,
                List.of(new BranchAssignmentRequest(1L, true),
                        new BranchAssignmentRequest(2L, false)));

        userService.updateUser(tenantId, userId, request);

        verify(userBranchRepository).save(org.mockito.Mockito.argThat((com.erp.platform.identity.domain.UserBranch ub) ->
                ub.getBranchId().equals(2L) && !ub.isPrimary()));
    }

    @Test
    @DisplayName("updateUser removes a deselected branch")
    void updateUserRemovesBranch() {
        Long tenantId = 1L;
        Long companyId = 100L;
        Long userId = 10L;
        User user = newUser(tenantId);
        ReflectionTestUtils.setField(user, "id", userId);

        com.erp.platform.identity.domain.UserBranch toRemove =
                existingAssignment(tenantId, companyId, userId, 2L, false);

        when(currentCompanyProvider.getCurrentCompanyIdOrNull()).thenReturn(companyId);
        when(userRepository.findByIdAndTenantId(userId, tenantId)).thenReturn(Optional.of(user));
        when(userRepository.save(any())).thenReturn(user);
        when(userBranchRepository.findByTenantIdAndUserId(tenantId, userId))
                .thenReturn(List.of(
                        existingAssignment(tenantId, companyId, userId, 1L, true),
                        toRemove));

        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 1L))
                .thenReturn(Optional.of(newBranch(tenantId, companyId, 1L, "HO")));

        UpdateUserRequest request = new UpdateUserRequest(
                null, null, null, null, null, null, null, null,
                List.of(new BranchAssignmentRequest(1L, true)));

        userService.updateUser(tenantId, userId, request);

        verify(userBranchRepository).delete(toRemove);
    }

    @Test
    @DisplayName("updateUser without branchAssignments preserves assignments")
    void updateUserPreservesAssignmentsWhenOmitted() {
        Long tenantId = 1L;
        Long userId = 10L;
        User user = newUser(tenantId);
        ReflectionTestUtils.setField(user, "id", userId);

        when(userRepository.findByIdAndTenantId(userId, tenantId)).thenReturn(Optional.of(user));
        when(userRepository.save(any())).thenReturn(user);

        UpdateUserRequest request = new UpdateUserRequest(
                "new@example.com", "New", "Name", null, null, null, null, null, null);

        userService.updateUser(tenantId, userId, request);

        org.mockito.Mockito.verifyNoInteractions(userBranchRepository, branchRepository);
        assertThat(user.getEmail()).isEqualTo("new@example.com");
    }

    @Test
    @DisplayName("updateUser rejects cross-company branch")
    void updateUserRejectsCrossCompanyBranch() {
        Long tenantId = 1L;
        Long companyId = 100L;
        Long userId = 10L;
        User user = newUser(tenantId);
        ReflectionTestUtils.setField(user, "id", userId);

        when(currentCompanyProvider.getCurrentCompanyIdOrNull()).thenReturn(companyId);
        when(userRepository.findByIdAndTenantId(userId, tenantId)).thenReturn(Optional.of(user));

        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, 999L))
                .thenReturn(Optional.empty());

        UpdateUserRequest request = new UpdateUserRequest(
                null, null, null, null, null, null, null, null,
                List.of(new BranchAssignmentRequest(999L, true)));

        assertThatThrownBy(() -> userService.updateUser(tenantId, userId, request))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private com.erp.platform.identity.domain.UserBranch existingAssignment(
            Long tenantId, Long companyId, Long userId, Long branchId, boolean isPrimary) {
        com.erp.platform.identity.domain.UserBranch assignment =
                com.erp.platform.identity.domain.UserBranch.assign(
                        java.util.UUID.randomUUID(), userId, branchId, tenantId, companyId,
                        "system", java.time.Instant.now(), isPrimary);
        return assignment;
    }

}
