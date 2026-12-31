package com.erp.business.finance.domain.cheque;

import com.erp.platform.data.entity.TenantScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Entity
@Table(
        name = "cheque_print_templates",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_cheque_print_template_name",
                        columnNames = {"tenant_id", "company_id", "template_name"}
                )
        },
        indexes = {
                @Index(name = "idx_cheque_print_templates_scope",
                        columnList = "tenant_id, company_id, is_default, is_active")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class ChequePrintTemplate extends TenantScopedEntity<Long> {

    private static final long serialVersionUID = 1L;

    @NotBlank
    @Column(name = "bank_name", nullable = false, length = 150)
    private String bankName;

    @NotBlank
    @Column(name = "template_name", nullable = false, length = 150)
    private String templateName;

    @NotNull
    @Builder.Default
    @Column(name = "page_width_mm", nullable = false, precision = 6, scale = 2)
    private BigDecimal pageWidthMm = bd("203.00");

    @NotNull
    @Builder.Default
    @Column(name = "page_height_mm", nullable = false, precision = 6, scale = 2)
    private BigDecimal pageHeightMm = bd("92.00");

    @NotNull
    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "date_format", nullable = false, length = 20)
    private ChequeDateFormat dateFormat = ChequeDateFormat.DDMMYYYY;

    @NotNull
    @Builder.Default
    @Column(name = "date_x_mm", nullable = false, precision = 6, scale = 2)
    private BigDecimal dateXMm = bd("150.00");

    @NotNull
    @Builder.Default
    @Column(name = "date_y_mm", nullable = false, precision = 6, scale = 2)
    private BigDecimal dateYMm = bd("12.00");

    @NotNull
    @Builder.Default
    @Column(name = "payee_x_mm", nullable = false, precision = 6, scale = 2)
    private BigDecimal payeeXMm = bd("24.00");

    @NotNull
    @Builder.Default
    @Column(name = "payee_y_mm", nullable = false, precision = 6, scale = 2)
    private BigDecimal payeeYMm = bd("27.00");

    @NotNull
    @Builder.Default
    @Column(name = "payee_width_mm", nullable = false, precision = 6, scale = 2)
    private BigDecimal payeeWidthMm = bd("130.00");

    @NotNull
    @Builder.Default
    @Column(name = "amount_words_line1_x_mm", nullable = false, precision = 6, scale = 2)
    private BigDecimal amountWordsLine1XMm = bd("32.00");

    @NotNull
    @Builder.Default
    @Column(name = "amount_words_line1_y_mm", nullable = false, precision = 6, scale = 2)
    private BigDecimal amountWordsLine1YMm = bd("36.00");

    @NotNull
    @Builder.Default
    @Column(name = "amount_words_line1_width_mm", nullable = false, precision = 6, scale = 2)
    private BigDecimal amountWordsLine1WidthMm = bd("115.00");

    @NotNull
    @Builder.Default
    @Column(name = "amount_words_line2_x_mm", nullable = false, precision = 6, scale = 2)
    private BigDecimal amountWordsLine2XMm = bd("18.00");

    @NotNull
    @Builder.Default
    @Column(name = "amount_words_line2_y_mm", nullable = false, precision = 6, scale = 2)
    private BigDecimal amountWordsLine2YMm = bd("44.00");

    @NotNull
    @Builder.Default
    @Column(name = "amount_figures_x_mm", nullable = false, precision = 6, scale = 2)
    private BigDecimal amountFiguresXMm = bd("156.00");

    @NotNull
    @Builder.Default
    @Column(name = "amount_figures_y_mm", nullable = false, precision = 6, scale = 2)
    private BigDecimal amountFiguresYMm = bd("41.00");

    @NotNull
    @Builder.Default
    @Column(name = "ac_payee_x_mm", nullable = false, precision = 6, scale = 2)
    private BigDecimal acPayeeXMm = bd("16.00");

    @NotNull
    @Builder.Default
    @Column(name = "ac_payee_y_mm", nullable = false, precision = 6, scale = 2)
    private BigDecimal acPayeeYMm = bd("12.00");

    @Builder.Default
    @Column(name = "is_default", nullable = false)
    private Boolean isDefault = false;

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    public static ChequePrintTemplate create(
            Long tenantId,
            Long companyId,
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
            String actor
    ) {
        ChequePrintTemplate tpl = ChequePrintTemplate.builder()
                .bankName(bankName.trim())
                .templateName(templateName.trim())
                .pageWidthMm(scale2(pageWidthMm, "203.00"))
                .pageHeightMm(scale2(pageHeightMm, "92.00"))
                .dateFormat(dateFormat != null ? dateFormat : ChequeDateFormat.DDMMYYYY)
                .dateXMm(scale2(dateXMm, "150.00"))
                .dateYMm(scale2(dateYMm, "12.00"))
                .payeeXMm(scale2(payeeXMm, "24.00"))
                .payeeYMm(scale2(payeeYMm, "27.00"))
                .payeeWidthMm(scale2(payeeWidthMm, "130.00"))
                .amountWordsLine1XMm(scale2(amountWordsLine1XMm, "32.00"))
                .amountWordsLine1YMm(scale2(amountWordsLine1YMm, "36.00"))
                .amountWordsLine1WidthMm(scale2(amountWordsLine1WidthMm, "115.00"))
                .amountWordsLine2XMm(scale2(amountWordsLine2XMm, "18.00"))
                .amountWordsLine2YMm(scale2(amountWordsLine2YMm, "44.00"))
                .amountFiguresXMm(scale2(amountFiguresXMm, "156.00"))
                .amountFiguresYMm(scale2(amountFiguresYMm, "41.00"))
                .acPayeeXMm(scale2(acPayeeXMm, "16.00"))
                .acPayeeYMm(scale2(acPayeeYMm, "12.00"))
                .isDefault(isDefault)
                .isActive(true)
                .build();
        tpl.assignScope(tenantId, companyId);
        tpl.setCreatedBy(actor);
        return tpl;
    }

    private static BigDecimal bd(String val) {
        return new BigDecimal(val).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale2(BigDecimal val, String fallback) {
        return val != null ? val.setScale(2, RoundingMode.HALF_UP) : bd(fallback);
    }
}
