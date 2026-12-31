package com.erp.business.finance.application.cheque;

import com.erp.business.finance.domain.cheque.ChequeDateFormat;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;

public final class ChequePrintDtos {

    private ChequePrintDtos() {
    }

    public record SaveChequeTemplateRequest(
            @NotBlank(message = "Bank name is required") String bankName,
            @NotBlank(message = "Template name is required") String templateName,
            @NotNull @DecimalMin("50.0") BigDecimal pageWidthMm,
            @NotNull @DecimalMin("40.0") BigDecimal pageHeightMm,
            @NotNull ChequeDateFormat dateFormat,
            @NotNull BigDecimal dateXMm,
            @NotNull BigDecimal dateYMm,
            @NotNull BigDecimal payeeXMm,
            @NotNull BigDecimal payeeYMm,
            @NotNull @DecimalMin("20.0") BigDecimal payeeWidthMm,
            @NotNull BigDecimal amountWordsLine1XMm,
            @NotNull BigDecimal amountWordsLine1YMm,
            @NotNull @DecimalMin("20.0") BigDecimal amountWordsLine1WidthMm,
            @NotNull BigDecimal amountWordsLine2XMm,
            @NotNull BigDecimal amountWordsLine2YMm,
            @NotNull BigDecimal amountFiguresXMm,
            @NotNull BigDecimal amountFiguresYMm,
            @NotNull BigDecimal acPayeeXMm,
            @NotNull BigDecimal acPayeeYMm,
            Boolean isDefault,
            Boolean isActive
    ) {
    }

    public record ChequePrintTemplateResponse(
            Long id,
            String bankName,
            String templateName,
            BigDecimal pageWidthMm,
            BigDecimal pageHeightMm,
            ChequeDateFormat dateFormat,
            BigDecimal dateXMm,
            BigDecimal dateYMm,
            BigDecimal payeeXMm,
            BigDecimal payeeYMm,
            BigDecimal payeeWidthMm,
            BigDecimal amountWordsLine1XMm,
            BigDecimal amountWordsLine1YMm,
            BigDecimal amountWordsLine1WidthMm,
            BigDecimal amountWordsLine2XMm,
            BigDecimal amountWordsLine2YMm,
            BigDecimal amountFiguresXMm,
            BigDecimal amountFiguresYMm,
            BigDecimal acPayeeXMm,
            BigDecimal acPayeeYMm,
            boolean isDefault,
            boolean isActive,
            Instant updatedAt
    ) {
    }
}
