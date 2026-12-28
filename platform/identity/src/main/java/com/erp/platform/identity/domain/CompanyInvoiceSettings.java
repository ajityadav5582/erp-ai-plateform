package com.erp.platform.identity.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Dynamic IRD bill design settings scoped per (tenant, company).
 * Controls the invoice format (Schedule 5 / 5kha / 6), layout template,
 * branding colors, logo URL, footer message, and toggles for mandatory IRD
 * fields (QR code, amount in words).
 */
@Entity
@Table(name = "company_invoice_settings",
        uniqueConstraints = @UniqueConstraint(name = "uk_company_invoice_settings_tenant_company",
                columnNames = {"tenant_id", "company_id"}),
        indexes = @Index(name = "idx_company_invoice_settings_company", columnList = "tenant_id, company_id"))
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CompanyInvoiceSettings {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "default_format", nullable = false, length = 16)
    private InvoiceFormat defaultFormat = InvoiceFormat.SCHEDULE_5;

    @Column(name = "layout_template", nullable = false, length = 32)
    private String layoutTemplate = "BANNER_SOLID";

    @Column(name = "primary_color", nullable = false, length = 7)
    private String primaryColor = "#1E40AF";

    @Column(name = "logo_url", length = 500)
    private String logoUrl;

    @Column(name = "footer_message", length = 255)
    private String footerMessage;

    @Column(name = "show_qr_code", nullable = false)
    private boolean showQrCode = true;

    @Column(name = "show_amount_words", nullable = false)
    private boolean showAmountWords = true;

    @Column(name = "abbreviated_limit", nullable = false, precision = 12, scale = 2)
    private java.math.BigDecimal abbreviatedLimit = new java.math.BigDecimal("10000.00");

    @Enumerated(EnumType.STRING)
    @Column(name = "default_paper_size", nullable = false, length = 16)
    private PaperSize defaultPaperSize = PaperSize.A4;

    @Enumerated(EnumType.STRING)
    @Column(name = "sales_paper_size", nullable = false, length = 16)
    private PaperSize salesPaperSize = PaperSize.A4;

    @Enumerated(EnumType.STRING)
    @Column(name = "pos_paper_size", nullable = false, length = 16)
    private PaperSize posPaperSize = PaperSize.THERMAL_80MM;

    @Enumerated(EnumType.STRING)
    @Column(name = "fuel_paper_size", nullable = false, length = 16)
    private PaperSize fuelPaperSize = PaperSize.THERMAL_80MM;

    @Column(name = "auto_print_pos", nullable = false)
    private boolean autoPrintPos = false;

    @Column(name = "stamp_image_url", columnDefinition = "TEXT")
    private String stampImageUrl;

    @Column(name = "signature_image_url", columnDefinition = "TEXT")
    private String signatureImageUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "stamp_signature_size", nullable = false, length = 16)
    private StampSignatureSize stampSignatureSize = StampSignatureSize.MEDIUM;

    @Column(name = "stamp_on_invoices", nullable = false)
    private boolean stampOnInvoices = false;

    @Column(name = "stamp_on_receipts", nullable = false)
    private boolean stampOnReceipts = false;

    @Column(name = "stamp_on_notes", nullable = false)
    private boolean stampOnNotes = false;

    @Column(name = "stamp_updated_by")
    private Long stampUpdatedBy;

    @Column(name = "stamp_updated_at")
    private Instant stampUpdatedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public static CompanyInvoiceSettings create(Long tenantId, Long companyId) {
        CompanyInvoiceSettings settings = new CompanyInvoiceSettings();
        settings.tenantId = tenantId;
        settings.companyId = companyId;
        settings.updatedAt = Instant.now();
        return settings;
    }

    public void touch() {
        this.updatedAt = Instant.now();
    }

    public enum InvoiceFormat {
        SCHEDULE_5,
        SCHEDULE_5KHA,
        SCHEDULE_6
    }

    public enum PaperSize {
        A4,
        A5,
        THERMAL_80MM,
        THERMAL_58MM
    }

    public enum StampSignatureSize {
        SMALL,
        MEDIUM,
        LARGE
    }
}
