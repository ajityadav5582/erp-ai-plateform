package com.erp.platform.identity.application;

import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BranchScopeGuardTest {

    @Mock
    private CurrentBranchProvider branchProvider;

    @Mock
    private BranchAccessEvaluator branchAccessEvaluator;

    @InjectMocks
    private BranchScopeGuard guard;

    @BeforeEach
    void clearContext() {
        BranchContext.clear();
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    void requireWritableBranchDelegatesToProvider() {
        when(branchProvider.getRequiredBranchId()).thenReturn(7L);

        assertThatCode(() -> org.assertj.core.api.Assertions.assertThat(guard.requireWritableBranch()).isEqualTo(7L))
                .doesNotThrowAnyException();
    }

    @Test
    void branchScopedWarehouseWithoutBranchIsRejected() {
        assertThatThrownBy(() -> guard.assertWarehouseWriteAccess(5L, null))
                .isInstanceOf(MissingBranchContextException.class);
        verify(branchAccessEvaluator, never()).verifyBranchAccess(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void branchScopedWarehouseWithMatchingBranchIsAllowed() {
        assertThatCode(() -> guard.assertWarehouseWriteAccess(5L, 5L))
                .doesNotThrowAnyException();
        verify(branchAccessEvaluator, times(2)).verifyBranchAccess(5L);
    }

    @Test
    void branchScopedWarehouseWithMismatchedBranchIsRejected() {
        assertThatThrownBy(() -> guard.assertWarehouseWriteAccess(5L, 9L))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void companyLevelWarehouseNeedsNoBranch() {
        assertThatCode(() -> guard.assertWarehouseWriteAccess(null, null))
                .doesNotThrowAnyException();
        verify(branchAccessEvaluator, never()).verifyBranchAccess(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void assertBranchAccessNullIsNoOp() {
        assertThatCode(() -> guard.assertBranchAccess(null)).doesNotThrowAnyException();
        verify(branchAccessEvaluator, never()).verifyBranchAccess(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void assertBranchAccessDelegatesToEvaluator() {
        guard.assertBranchAccess(5L);
        verify(branchAccessEvaluator).verifyBranchAccess(5L);
    }

    @Test
    void threeArgAssertBranchAccessDelegatesToEvaluator() {
        guard.assertBranchAccess(1L, 2L, 5L);
        verify(branchAccessEvaluator).verifyBranchAccess(1L, 2L, 5L);
    }

    @Test
    void threeArgAssertBranchAccessNullIsNoOp() {
        assertThatCode(() -> guard.assertBranchAccess(1L, 2L, null)).doesNotThrowAnyException();
        verify(branchAccessEvaluator, never()).verifyBranchAccess(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void verifyBranchOwnershipDelegatesToEvaluator() {
        guard.verifyBranchOwnership(1L, 2L, 5L);
        verify(branchAccessEvaluator).verifyBranchOwnership(1L, 2L, 5L);
    }

    @Test
    void assertBranchAccessDoesNotSkipOwnershipCheckWhenAllBranchesAllowedForDifferentBranch() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(), true));

        guard.assertBranchAccess(6L);

        verify(branchAccessEvaluator).verifyBranchAccess(6L);
    }
}