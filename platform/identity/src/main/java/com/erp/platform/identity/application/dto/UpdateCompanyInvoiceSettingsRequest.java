package com.erp.platform.identity.application.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Request to update dynamic IRD bill design settings for a company.
 */
public record UpdateCompanyInvoiceSettingsRequest(
        @Pattern(regexp = "SCHEDULE_5|SCHEDULE_5KHA|SCHEDULE_6",
                message = "defaultFormat must be one of: SCHEDULE_5, SCHEDULE_5KHA, SCHEDULE_6")
        String defaultFormat,

        @Size(max = 32)
        @Pattern(regexp = "BANNER_SOLID|BANNER_GRADIENT|MINIMAL",
                message = "layoutTemplate must be one of: BANNER_SOLID, BANNER_GRADIENT, MINIMAL")
        String layoutTemplate,

        @Pattern(regexp = "^#[0-9A-Fa-f]{6}$",
                message = "primaryColor must be a valid hex color (e.g. #1E40AF)")
        String primaryColor,

        @Size(max = 500)
        String logoUrl,

        @Size(max = 255)
        String footerMessage,

        Boolean showQrCode,

        Boolean showAmountWords,

        @DecimalMin("0")
        @DecimalMax("999999999.99")
        BigDecimal abbreviatedLimit,

        @Pattern(regexp = "A4|A5|THERMAL_80MM|THERMAL_58MM",
                message = "defaultPaperSize must be one of: A4, A5, THERMAL_80MM, THERMAL_58MM")
        String defaultPaperSize,

        @Pattern(regexp = "A4|A5|THERMAL_80MM|THERMAL_58MM",
                message = "salesPaperSize must be one of: A4, A5, THERMAL_80MM, THERMAL_58MM")
        String salesPaperSize,

        @Pattern(regexp = "A4|A5|THERMAL_80MM|THERMAL_58MM",
                message = "posPaperSize must be one of: A4, A5, THERMAL_80MM, THERMAL_58MM")
        String posPaperSize,

        @Pattern(regexp = "A4|A5|THERMAL_80MM|THERMAL_58MM",
                message = "fuelPaperSize must be one of: A4, A5, THERMAL_80MM, THERMAL_58MM")
        String fuelPaperSize,

        Boolean autoPrintPos
) {
}
