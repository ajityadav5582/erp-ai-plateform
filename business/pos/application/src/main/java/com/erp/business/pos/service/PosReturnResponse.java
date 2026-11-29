package com.erp.business.pos.service;

import java.math.BigDecimal;

public record PosReturnResponse(
        Long returnTransactionId,
        String creditNoteNumber,
        Long originalTransactionId,
        String originalTransactionNumber,
        String customerName,
        BigDecimal totalAmount,
        BigDecimal taxableAmount,
        BigDecimal vatAmount,
        String reason
) {}

