package com.erp.business.procurement.analytics;

import com.erp.business.procurement.analytics.dto.ProcurementAnalyticsDto.AuthorizedSections;
import com.erp.business.procurement.shared.security.ProcurementPermissions;
import com.erp.business.procurement.shared.security.PurchaseOrderPermissions;
import com.erp.business.procurement.shared.security.PurchaseRequisitionPermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Package-private shared scope, permission, validation, and JDBC coercion helpers
 * reused across Phase 1 and Phase 2 procurement analytics services.
 */
final class ProcurementAnalyticsSupport {

    static final int MONEY_SCALE = 4;
    static final int MAX_SPAN_DAYS = 732;
    static final String DEFAULT_CURRENCY = "NPR";

    private ProcurementAnalyticsSupport() {
    }

    static void requireTenantCompany(Long tenantId, Long companyId) {
        if (tenantId == null || companyId == null) {
            throw new ValidationException("A tenant and company scope are required");
        }
    }

    static void validateDateWindow(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new ValidationException("Analytics 'from' date must not be after 'to' date");
        }
        if (ChronoUnit.DAYS.between(from, to) > MAX_SPAN_DAYS) {
            throw new ValidationException("Analytics window cannot exceed " + MAX_SPAN_DAYS + " days");
        }
    }

    static AuthorizedSections resolveAuthorizedSections(BusinessContextAccessor context) {
        boolean requisitions = hasPermission(context, PurchaseRequisitionPermissions.VIEW)
                || hasPermission(context, PurchaseRequisitionPermissions.APPROVE)
                || hasPermission(context, PurchaseRequisitionPermissions.REJECT);
        boolean purchaseOrders = hasPermission(context, PurchaseOrderPermissions.VIEW);
        boolean goodsReceipts = hasPermission(context, ProcurementPermissions.GOODS_RECEIPT_VIEW);
        boolean purchaseInvoices = hasPermission(context, ProcurementPermissions.PURCHASE_INVOICE_VIEW);
        boolean purchaseReturns = hasPermission(context, ProcurementPermissions.PURCHASE_RETURN_VIEW) || purchaseInvoices;
        boolean supplierPayments = hasPermission(context, ProcurementPermissions.SUPPLIER_PAYMENT_VIEW);
        return new AuthorizedSections(
                requisitions, purchaseOrders, goodsReceipts, purchaseInvoices, purchaseReturns, supplierPayments);
    }

    static boolean hasPermission(BusinessContextAccessor context, String permission) {
        return context != null && context.hasPermission(permission);
    }

    static Long resolveBranchFilter(
            BranchScopeGuard branchScopeGuard,
            Long requestedBranchId,
            boolean companyWide
    ) {
        if (companyWide) {
            if (requestedBranchId != null) {
                throw new ValidationException("Cannot combine explicit branchId with companyWide=true");
            }
            if (!hasAllBranchAccess(branchScopeGuard)) {
                throw new UnauthorizedBranchAccessException(
                        "Company-wide procurement analytics require owner or tenant admin privileges");
            }
            return null;
        }

        if (branchScopeGuard != null) {
            return branchScopeGuard.resolveAuthorizedReadBranch(requestedBranchId, true);
        }

        BranchReadScope.BranchReadPolicy policy = BranchReadScope.resolveReadPolicy();
        if (policy instanceof BranchReadScope.BranchReadPolicy.SingleBranch single) {
            if (requestedBranchId != null && !requestedBranchId.equals(single.branchId())) {
                throw new UnauthorizedBranchAccessException(
                        "Branch " + requestedBranchId + " does not match selected branch " + single.branchId());
            }
            return single.branchId();
        }
        if (policy instanceof BranchReadScope.BranchReadPolicy.CompanyWide) {
            return requestedBranchId;
        }
        if (policy instanceof BranchReadScope.BranchReadPolicy.RestrictedBranches restricted) {
            if (requestedBranchId != null) {
                if (!restricted.branchIds().contains(requestedBranchId)) {
                    throw new UnauthorizedBranchAccessException(
                            "User is not authorized for branch " + requestedBranchId);
                }
                return requestedBranchId;
            }
            throw new MissingBranchContextException();
        }
        Long selected = BranchReadScope.resolveReadBranchId();
        if (selected != null) {
            if (requestedBranchId != null && !selected.equals(requestedBranchId)) {
                throw new UnauthorizedBranchAccessException(
                        "Branch " + requestedBranchId + " does not match selected branch " + selected);
            }
            return selected;
        }
        throw new MissingBranchContextException();
    }

    private static boolean hasAllBranchAccess(BranchScopeGuard branchScopeGuard) {
        if (branchScopeGuard != null) {
            return branchScopeGuard.hasAllBranchAccess();
        }
        return BranchReadScope.resolveReadPolicy() instanceof BranchReadScope.BranchReadPolicy.CompanyWide;
    }

    static ScopeFilter scopeWhere(String alias, Long tenantId, Long companyId, Long branchId) {
        StringBuilder clause = new StringBuilder(alias)
                .append(".tenant_id = ? AND ")
                .append(alias)
                .append(".company_id = ?");
        List<Object> params = new ArrayList<>(3);
        params.add(tenantId);
        params.add(companyId);
        if (branchId != null) {
            clause.append(" AND (").append(alias).append(".branch_id IS NULL OR ")
                    .append(alias).append(".branch_id = ?)");
            params.add(branchId);
        }
        return new ScopeFilter(clause.toString(), params);
    }

    static String normalizeCurrency(String raw) {
        return raw != null && !raw.isBlank() ? raw.trim().toUpperCase(Locale.ROOT) : DEFAULT_CURRENCY;
    }

    static BigDecimal scaleMoney(BigDecimal val) {
        return (val != null ? val : BigDecimal.ZERO).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    static BigDecimal toMoney(Object val) {
        if (val == null) return scaleMoney(BigDecimal.ZERO);
        if (val instanceof BigDecimal bd) return scaleMoney(bd);
        if (val instanceof Number n) return scaleMoney(BigDecimal.valueOf(n.doubleValue()));
        return scaleMoney(new BigDecimal(val.toString()));
    }

    static BigDecimal toQty(Object val) {
        if (val == null) return BigDecimal.ZERO;
        if (val instanceof BigDecimal bd) return bd.setScale(6, RoundingMode.HALF_UP);
        if (val instanceof Number n) return BigDecimal.valueOf(n.doubleValue()).setScale(6, RoundingMode.HALF_UP);
        return new BigDecimal(val.toString()).setScale(6, RoundingMode.HALF_UP);
    }

    static LocalDate toLocalDate(Object val) {
        if (val == null) return null;
        if (val instanceof LocalDate ld) return ld;
        if (val instanceof Date d) return d.toLocalDate();
        if (val instanceof Timestamp ts) return ts.toLocalDateTime().toLocalDate();
        return LocalDate.parse(val.toString());
    }

    static long toLong(Object val) {
        if (val instanceof Number n) return n.longValue();
        return val != null ? Long.parseLong(val.toString()) : 0L;
    }

    static String str(Object val) {
        return val != null ? val.toString().trim() : "";
    }

    static Double sharePercent(BigDecimal part, BigDecimal total) {
        if (part == null || total == null || total.compareTo(BigDecimal.ZERO) <= 0) {
            return 0.0;
        }
        return part.multiply(BigDecimal.valueOf(100))
                .divide(total, 1, RoundingMode.HALF_UP)
                .doubleValue();
    }

    static double round1(double val) {
        return Math.round(val * 10.0) / 10.0;
    }

    record ScopeFilter(String clause, List<Object> params) {
        Object[] paramsArray() {
            return params.toArray();
        }
    }
}
