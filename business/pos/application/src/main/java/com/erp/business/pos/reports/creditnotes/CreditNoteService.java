package com.erp.business.pos.reports.creditnotes;

import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
public class CreditNoteService {

    private final PosTransactionRepository repository;

    private BranchScopeGuard branchScopeGuard;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    public CreditNoteService(PosTransactionRepository repository) {
        this.repository = repository;
    }

    public List<CreditNoteRow> fetch(Long companyId) {
        Long branchId = branchScopeGuard != null
                ? branchScopeGuard.resolveAuthorizedReadBranch(null, true)
                : BranchReadScope.resolveReadBranchId();
        return repository.findCreditNotes(companyId, branchId).stream().map(r -> new CreditNoteRow(
                String.valueOf(r[1]),
                (String) r[0],
                (String) r[0], // placeholder original invoice
                (String) r[2],
                (String) r[3],
                toBd(r[4]),
                toBd(r[5]),
                toBd(r[6]),
                (String) r[7],
                String.valueOf(r[8])
        )).toList();
    }

    private BigDecimal toBd(Object o) {
        if (o == null) return BigDecimal.ZERO;
        if (o instanceof BigDecimal) return (BigDecimal) o;
        return new BigDecimal(o.toString());
    }
}
