package com.erp.business.procurement.supplierpayment.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ApplyAdvanceFifoRequest(@NotNull @Positive Long supplierId, @NotNull @Positive Long purchaseInvoiceId) {}
