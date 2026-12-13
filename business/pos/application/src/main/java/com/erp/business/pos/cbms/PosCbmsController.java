package com.erp.business.pos.cbms;

import com.erp.platform.security.annotation.RequiresModule;

import com.erp.business.pos.domain.PosTransaction;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.business.pos.shared.security.PosTransactionPermissions;
import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.security.annotation.RequiresPermission;
import com.erpai.integration.ird.config.IrdProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * CBMS operations for POS: a manual sync trigger for a stuck bill and an
 * outbox depth gauge for monitoring.
 *
 * <p>The routine path is the scheduled {@link PosCbmsSyncWorker}; these
 * endpoints exist for operators, not for the checkout flow.
 */
@RestController
@RequestMapping("/api/v1/pos/cbms")
@RequiredArgsConstructor
@RequiresModule("POS")
public class PosCbmsController {

    private final PosCbmsSyncWorker syncWorker;
    private final PosTransactionRepository transactionRepository;
    private final BusinessContextAccessor context;
    private final IrdProperties irdProperties;

    private BranchScopeGuard branchScopeGuard;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @PostMapping("/transactions/{id}/sync")
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_VIEW)
    public ResponseEntity<PosCbmsSyncResult> syncTransaction(@PathVariable Long id) {
        PosTransaction transaction = transactionRepository
                .findByTenantIdAndCompanyIdAndId(context.getTenantId(), context.getCompanyId(), id)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found with ID: " + id));

        if (branchScopeGuard != null && transaction.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(transaction.getBranchId());
        }

        PosCbmsSyncResult result = syncWorker.syncTransaction(transaction);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/status")
    @RequiresPermission(PosTransactionPermissions.POS_TRANSACTION_VIEW)
    public ResponseEntity<Map<String, Object>> getStatus(
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean companyWide) {
        Long effectiveBranch = resolveStatusBranch(branchId, companyWide);

        long pending = effectiveBranch == null
                ? transactionRepository.countPendingCbms(context.getTenantId(), context.getCompanyId())
                : transactionRepository.countPendingCbmsByBranchOrNull(
                        context.getTenantId(), context.getCompanyId(), effectiveBranch);

        return ResponseEntity.ok(Map.of(
                "pendingTransactions", pending,
                "enabled", irdProperties.isEnabled(),
                "companyWide", effectiveBranch == null
        ));
    }

    private Long resolveStatusBranch(Long branchId, boolean companyWide) {
        if (companyWide) {
            boolean allowed = branchScopeGuard != null
                    ? branchScopeGuard.hasAllBranchAccess()
                    : BranchReadScope.resolveReadPolicy() instanceof BranchReadScope.BranchReadPolicy.CompanyWide;
            if (!allowed) {
                throw new UnauthorizedBranchAccessException(
                        "Company-wide CBMS status requires owner or tenant admin privileges");
            }
            return null;
        }
        return branchScopeGuard != null
                ? branchScopeGuard.resolveAuthorizedReadBranch(branchId, true)
                : (branchId != null ? branchId : BranchReadScope.resolveReadBranchId());
    }
}
