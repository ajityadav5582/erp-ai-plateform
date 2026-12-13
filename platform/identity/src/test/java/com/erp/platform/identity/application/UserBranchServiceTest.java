package com.erp.platform.identity.application;

import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.domain.BranchStatus;
import com.erp.platform.identity.domain.UserBranch;
import com.erp.platform.identity.domain.exception.CannotAssignInactiveBranchException;
import com.erp.platform.identity.domain.exception.CannotRemoveLastBranchException;
import com.erp.platform.identity.domain.exception.UserBranchNotFoundException;
import com.erp.platform.identity.application.dto.AssignBranchRequest;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserBranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserRepository;
import com.erp.platform.identity.domain.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserBranchServiceTest {

    @Mock
    private UserBranchRepository userBranchRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private BranchRepository branchRepository;

    @Mock
    private CurrentTenantProvider currentTenantProvider;

    @Mock
    private CurrentCompanyProvider currentCompanyProvider;

    @InjectMocks
    private UserBranchService userBranchService;

    private UserBranch assignment(UUID id, Long userId, Long branchId, Long tenantId,
                                  Long companyId, boolean primary) {
        return UserBranch.assign(id, userId, branchId, tenantId, companyId, "system", Instant.now(), primary);
    }

    @Test
    @DisplayName("removeBranch deletes a non-primary assignment when others remain")
    void removeNonPrimaryDeletesAssignment() {
        UUID userBranchId = UUID.randomUUID();
        Long tenantId = 1L;
        Long companyId = 4L;

        when(currentTenantProvider.getCurrentTenantId()).thenReturn(tenantId);
        when(currentCompanyProvider.getCurrentCompanyIdOrNull()).thenReturn(companyId);

        UserBranch target = assignment(userBranchId, 2L, 3L, tenantId, companyId, false);
        UserBranch other = assignment(UUID.randomUUID(), 2L, 5L, tenantId, companyId, true);
        when(userBranchRepository.findByUserBranchIdAndTenantIdAndCompanyId(userBranchId, tenantId, companyId))
                .thenReturn(Optional.of(target));
        when(userBranchRepository.findByTenantIdAndUserId(tenantId, 2L))
                .thenReturn(List.of(target, other));

        userBranchService.removeBranch(userBranchId);

        verify(userBranchRepository).delete(target);
        verify(userBranchRepository, never()).save(other);
    }

    @Test
    @DisplayName("removeBranch promotes a remaining assignment when the primary is removed")
    void removePrimaryPromotesRemaining() {
        UUID userBranchId = UUID.randomUUID();
        Long tenantId = 1L;
        Long companyId = 4L;

        when(currentTenantProvider.getCurrentTenantId()).thenReturn(tenantId);
        when(currentCompanyProvider.getCurrentCompanyIdOrNull()).thenReturn(companyId);

        UserBranch target = assignment(userBranchId, 2L, 3L, tenantId, companyId, true);
        UserBranch other = assignment(UUID.randomUUID(), 2L, 5L, tenantId, companyId, false);
        when(userBranchRepository.findByUserBranchIdAndTenantIdAndCompanyId(userBranchId, tenantId, companyId))
                .thenReturn(Optional.of(target));
        when(userBranchRepository.findByTenantIdAndUserId(tenantId, 2L))
                .thenReturn(List.of(target, other));

        userBranchService.removeBranch(userBranchId);

        verify(userBranchRepository).delete(target);
        assertThat(other.isPrimary()).isTrue();
        verify(userBranchRepository).save(other);
    }

    @Test
    @DisplayName("removeBranch rejects removal of the last assignment")
    void removeLastAssignmentRejected() {
        UUID userBranchId = UUID.randomUUID();
        Long tenantId = 1L;
        Long companyId = 4L;

        when(currentTenantProvider.getCurrentTenantId()).thenReturn(tenantId);
        when(currentCompanyProvider.getCurrentCompanyIdOrNull()).thenReturn(companyId);

        UserBranch target = assignment(userBranchId, 2L, 3L, tenantId, companyId, true);
        when(userBranchRepository.findByUserBranchIdAndTenantIdAndCompanyId(userBranchId, tenantId, companyId))
                .thenReturn(Optional.of(target));
        when(userBranchRepository.findByTenantIdAndUserId(tenantId, 2L))
                .thenReturn(List.of(target));

        assertThatThrownBy(() -> userBranchService.removeBranch(userBranchId))
                .isInstanceOf(CannotRemoveLastBranchException.class);

        verify(userBranchRepository, never()).delete(target);
    }

    @Test
    @DisplayName("removeBranch throws not found when the public UUID is unknown")
    void removeBranchByUuidNotFoundThrows() {
        UUID userBranchId = UUID.randomUUID();
        Long tenantId = 1L;

        when(currentTenantProvider.getCurrentTenantId()).thenReturn(tenantId);
        when(currentCompanyProvider.getCurrentCompanyIdOrNull()).thenReturn(null);
        when(userBranchRepository.findByUserBranchIdAndTenantId(userBranchId, tenantId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> userBranchService.removeBranch(userBranchId))
                .isInstanceOf(UserBranchNotFoundException.class);
    }

    @Test
    @DisplayName("assignBranch rejects an INACTIVE branch")
    void assignInactiveBranchRejected() {
        Long tenantId = 1L;
        Long companyId = 4L;
        Long userId = 2L;
        Long branchId = 3L;

        when(currentTenantProvider.getCurrentTenantId()).thenReturn(tenantId);
        when(currentCompanyProvider.getCurrentCompanyIdOrNull()).thenReturn(companyId);
        User user = mockUser(userId);
        when(userRepository.findByIdAndTenantId(userId, tenantId))
                .thenReturn(Optional.of(user));
        Branch inactive = Branch.create(tenantId, companyId, "B3", "Branch 3");
        inactive.deactivate();
        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, branchId))
                .thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> userBranchService.assignBranch(
                new AssignBranchRequest(userId, branchId, true)))
                .isInstanceOf(CannotAssignInactiveBranchException.class);

        verify(userBranchRepository, never()).save(anyUserBranch());
    }

    @Test
    @DisplayName("assignBranch rejects making an INACTIVE branch primary")
    void assignInactiveBranchAsPrimaryRejected() {
        Long tenantId = 1L;
        Long companyId = 4L;
        Long userId = 2L;
        Long branchId = 3L;

        when(currentTenantProvider.getCurrentTenantId()).thenReturn(tenantId);
        when(currentCompanyProvider.getCurrentCompanyIdOrNull()).thenReturn(companyId);
        User user = mockUser(userId);
        when(userRepository.findByIdAndTenantId(userId, tenantId))
                .thenReturn(Optional.of(user));
        Branch inactive = Branch.create(tenantId, companyId, "B3", "Branch 3");
        inactive.deactivate();
        when(branchRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, branchId))
                .thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> userBranchService.assignBranch(
                new AssignBranchRequest(userId, branchId, true)))
                .isInstanceOf(CannotAssignInactiveBranchException.class);
    }

    private User mockUser(Long id) {
        return org.mockito.Mockito.mock(User.class);
    }

    private UserBranch anyUserBranch() {
        return assignment(UUID.randomUUID(), 2L, 3L, 1L, 4L, false);
    }
}