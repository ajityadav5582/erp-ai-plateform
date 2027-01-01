package com.erp.business.pos.reports.salesbook;

import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;

@Service
public class SalesBookService {

    private final PosTransactionRepository repository;

    private BranchScopeGuard branchScopeGuard;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    public SalesBookService(PosTransactionRepository repository) {
        this.repository = repository;
    }

    public List<SalesBookRow> fetch(Long companyId) {
        return fetch(null, companyId, null, null, false);
    }

    public List<SalesBookRow> fetch(Long companyId, Long requestedBranchId, boolean includeAllBranches) {
        return fetch(null, companyId, null, requestedBranchId, includeAllBranches);
    }

    public List<SalesBookRow> fetch(
            Long tenantId,
            Long companyId,
            Long fiscalYearId,
            Long requestedBranchId,
            boolean includeAllBranches
    ) {
        Long branchId;
        if (branchScopeGuard != null) {
            branchId = branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(requestedBranchId, includeAllBranches);
        } else if (includeAllBranches) {
            if (!(BranchReadScope.resolveReadPolicy() instanceof BranchReadScope.BranchReadPolicy.CompanyWide)) {
                throw new com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException(
                        "Company-wide consolidated view requires Head Office / company-wide admin privileges");
            }
            branchId = null;
        } else {
            branchId = requestedBranchId != null ? requestedBranchId : BranchReadScope.resolveReadBranchId();
        }
        return repository.findSalesBook(tenantId, companyId, fiscalYearId, branchId).stream().map(r -> {
            LocalDate adDate = toLocalDate(r[1]);
            String dateAd = adDate != null ? adDate.toString() : (r[1] != null ? String.valueOf(r[1]) : "");
            String dateBs = adDate != null ? toBsString(adDate) : dateAd;
            return new SalesBookRow(
                    dateBs,
                    dateAd,
                    (String) r[0],
                    (String) r[2],
                    (String) r[3],
                    toBd(r[4]),
                    toBd(r[5]),
                    toBd(r[6]),
                    toBd(r[7]),
                    toBd(r[8]),
                    String.valueOf(r[9])
            );
        }).toList();
    }

    private static LocalDate toLocalDate(Object o) {
        if (o == null) return null;
        if (o instanceof LocalDate ld) return ld;
        if (o instanceof Date d) return d.toLocalDate();
        if (o instanceof Timestamp ts) return ts.toLocalDateTime().toLocalDate();
        String s = o.toString().trim();
        if (s.length() >= 10) {
            try {
                return LocalDate.parse(s.substring(0, 10));
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }

    private static String toBsString(LocalDate adDate) {
        try {
            return NepaliDateConverter.format(adDate);
        } catch (Exception e) {
            return adDate.toString();
        }
    }

    private BigDecimal toBd(Object o) {
        if (o == null) return BigDecimal.ZERO;
        if (o instanceof BigDecimal) return (BigDecimal) o;
        return new BigDecimal(o.toString());
    }
}
