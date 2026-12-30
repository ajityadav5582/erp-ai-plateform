package com.erp.platform.shared.payment;

import java.util.List;

/**
 * Cross-module port allowing business modules (POS, Sales, Finance) to initiate
 * and query centralized digital payments without depending on {@code :integration}.
 */
public interface PaymentGatewayPort {

    PaymentIntentResponse initiatePayment(PaymentIntentRequest request);

    PaymentStatusResponse getStatus(Long tenantId, Long companyId, String internalRef);

    List<EnabledPaymentProviderSummary> getEnabledProvidersForBranch(Long tenantId, Long companyId, Long branchId);
}
