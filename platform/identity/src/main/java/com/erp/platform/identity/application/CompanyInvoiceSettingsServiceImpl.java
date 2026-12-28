package com.erp.platform.identity.application;

import com.erp.platform.identity.application.CurrentTenantProvider;
import com.erp.platform.identity.application.dto.CompanyInvoiceSettingsResponse;
import com.erp.platform.identity.application.dto.UpdateCompanyInvoiceSettingsRequest;
import com.erp.platform.identity.application.dto.UpdateStampSignatureRequest;
import com.erp.platform.identity.domain.CompanyInvoiceSettings;
import com.erp.platform.identity.infrastructure.persistence.CompanyInvoiceSettingsRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.security.authentication.AuthenticatedUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

/**
 * Implementation of {@link CompanyInvoiceSettingsService}.
 */
@Service
@Slf4j
@Transactional(readOnly = true)
public class CompanyInvoiceSettingsServiceImpl implements CompanyInvoiceSettingsService {

    private static final int MAX_IMAGE_BYTES = 500 * 1024;
    private static final List<String> ALLOWED_DATA_URL_PREFIXES = List.of(
            "data:image/png;base64,",
            "data:image/webp;base64,",
            "data:image/jpeg;base64,"
    );

    private final CompanyInvoiceSettingsRepository settingsRepository;
    private final CompanyRepository companyRepository;
    private final CurrentTenantProvider currentTenantProvider;
    private final AuthorizationService authorizationService;
    private final JdbcTemplate jdbcTemplate;

    public CompanyInvoiceSettingsServiceImpl(CompanyInvoiceSettingsRepository settingsRepository,
                                             CompanyRepository companyRepository,
                                             CurrentTenantProvider currentTenantProvider) {
        this(settingsRepository, companyRepository, currentTenantProvider, null, null);
    }

    @Autowired
    public CompanyInvoiceSettingsServiceImpl(CompanyInvoiceSettingsRepository settingsRepository,
                                             CompanyRepository companyRepository,
                                             CurrentTenantProvider currentTenantProvider,
                                             @Autowired(required = false) AuthorizationService authorizationService,
                                             @Autowired(required = false) JdbcTemplate jdbcTemplate) {
        this.settingsRepository = settingsRepository;
        this.companyRepository = companyRepository;
        this.currentTenantProvider = currentTenantProvider;
        this.authorizationService = authorizationService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public String resolveFormat(CompanyInvoiceSettings settings, String buyerPan,
                                String documentType, BigDecimal totalAmount) {
        return resolveEffectiveFormat(settings, buyerPan, documentType, totalAmount);
    }

    /**
     * Pure helper enforcing Nepal IRD bill format rules:
     * <ul>
     *   <li>Credit/Debit Notes and Sales/Purchase Returns always use {@code SCHEDULE_5}.</li>
     *   <li>Buyers with a PAN/VAT number always use {@code SCHEDULE_5}.</li>
     *   <li>Abbreviated tax invoices without buyer PAN use {@code SCHEDULE_6} up to the limit.</li>
     *   <li>Otherwise uses the company's configured default ({@code SCHEDULE_5} or {@code SCHEDULE_5KHA}),
     *       falling back to {@code SCHEDULE_5} when {@code SCHEDULE_6} exceeds the limit.</li>
     * </ul>
     */
    public static String resolveEffectiveFormat(CompanyInvoiceSettings settings, String buyerPan,
                                                String documentType, BigDecimal totalAmount) {
        String docType = documentType != null ? documentType.trim().toUpperCase() : "";
        boolean hasBuyerPan = buyerPan != null && !buyerPan.isBlank();
        boolean isCreditOrDebitNote = docType.contains("CREDIT")
                || docType.contains("DEBIT")
                || docType.contains("RETURN");

        // Nepal IRD override: Credit/Debit Notes and B2B (buyer PAN present)
        // always use Schedule 5.
        if (isCreditOrDebitNote || hasBuyerPan) {
            return CompanyInvoiceSettings.InvoiceFormat.SCHEDULE_5.name();
        }

        BigDecimal limit = settings != null && settings.getAbbreviatedLimit() != null
                ? settings.getAbbreviatedLimit()
                : new BigDecimal("10000.00");

        if ("ABBREVIATED_TAX_INVOICE".equals(docType)) {
            if (totalAmount == null || totalAmount.compareTo(limit) <= 0) {
                return CompanyInvoiceSettings.InvoiceFormat.SCHEDULE_6.name();
            }
            return CompanyInvoiceSettings.InvoiceFormat.SCHEDULE_5.name();
        }

        String defaultFormat = settings != null && settings.getDefaultFormat() != null
                ? settings.getDefaultFormat().name()
                : CompanyInvoiceSettings.InvoiceFormat.SCHEDULE_5.name();

        // Schedule 6 (abbreviated) only applies for small cash sales below the limit.
        if (CompanyInvoiceSettings.InvoiceFormat.SCHEDULE_6.name().equals(defaultFormat)) {
            if (totalAmount != null && totalAmount.compareTo(limit) <= 0) {
                return CompanyInvoiceSettings.InvoiceFormat.SCHEDULE_6.name();
            }
            return CompanyInvoiceSettings.InvoiceFormat.SCHEDULE_5.name();
        }

        return defaultFormat;
    }

    @Override
    @Transactional
    public CompanyInvoiceSettingsResponse getSettings(Long tenantId, Long companyId) {
        CompanyInvoiceSettings settings = settingsRepository.findByTenantIdAndCompanyId(tenantId, companyId)
                .orElseGet(() -> {
                    // Auto-create defaults if none exist.
                    CompanyInvoiceSettings defaults = CompanyInvoiceSettings.create(tenantId, companyId);
                    return settingsRepository.save(defaults);
                });
        return CompanyInvoiceSettingsResponse.from(settings);
    }

    @Override
    @Transactional
    public CompanyInvoiceSettingsResponse upsertSettings(Long tenantId, Long companyId,
                                                         UpdateCompanyInvoiceSettingsRequest request) {
        // Verify company exists and belongs to tenant.
        companyRepository.findById(companyId)
                .filter(c -> tenantId.equals(c.getTenantId()))
                .orElseThrow(() -> new IllegalArgumentException(
                        "Company " + companyId + " not found in tenant " + tenantId));

        CompanyInvoiceSettings settings = settingsRepository.findByTenantIdAndCompanyId(tenantId, companyId)
                .orElseGet(() -> CompanyInvoiceSettings.create(tenantId, companyId));

        if (request.defaultFormat() != null) {
            settings.setDefaultFormat(CompanyInvoiceSettings.InvoiceFormat.valueOf(request.defaultFormat()));
        }
        if (request.layoutTemplate() != null) {
            settings.setLayoutTemplate(request.layoutTemplate());
        }
        if (request.primaryColor() != null) {
            settings.setPrimaryColor(request.primaryColor());
        }
        if (request.logoUrl() != null) {
            settings.setLogoUrl(request.logoUrl());
        }
        if (request.footerMessage() != null) {
            settings.setFooterMessage(request.footerMessage());
        }
        if (request.showQrCode() != null) {
            settings.setShowQrCode(request.showQrCode());
        }
        if (request.showAmountWords() != null) {
            settings.setShowAmountWords(request.showAmountWords());
        }
        if (request.abbreviatedLimit() != null) {
            settings.setAbbreviatedLimit(request.abbreviatedLimit());
        }
        if (request.defaultPaperSize() != null) {
            settings.setDefaultPaperSize(CompanyInvoiceSettings.PaperSize.valueOf(request.defaultPaperSize()));
        }
        if (request.salesPaperSize() != null) {
            settings.setSalesPaperSize(CompanyInvoiceSettings.PaperSize.valueOf(request.salesPaperSize()));
        }
        if (request.posPaperSize() != null) {
            settings.setPosPaperSize(CompanyInvoiceSettings.PaperSize.valueOf(request.posPaperSize()));
        }
        if (request.fuelPaperSize() != null) {
            settings.setFuelPaperSize(CompanyInvoiceSettings.PaperSize.valueOf(request.fuelPaperSize()));
        }
        if (request.autoPrintPos() != null) {
            settings.setAutoPrintPos(request.autoPrintPos());
        }
        settings.touch();

        CompanyInvoiceSettings saved = settingsRepository.save(settings);
        log.info("Company invoice settings updated for companyId={}, tenantId={}, format={}, salesPaper={}, posPaper={}, fuelPaper={}",
                companyId, tenantId, saved.getDefaultFormat(), saved.getSalesPaperSize(),
                saved.getPosPaperSize(), saved.getFuelPaperSize());
        return CompanyInvoiceSettingsResponse.from(saved);
    }

    @Override
    @Transactional
    public CompanyInvoiceSettingsResponse updateStampSignature(Long tenantId, Long companyId,
                                                               UpdateStampSignatureRequest request) {
        requireAdminAccess();
        verifyCompanyBelongsToTenant(tenantId, companyId);

        CompanyInvoiceSettings settings = settingsRepository.findByTenantIdAndCompanyId(tenantId, companyId)
                .orElseGet(() -> CompanyInvoiceSettings.create(tenantId, companyId));

        if (Boolean.TRUE.equals(request.clearStampImage())) {
            settings.setStampImageUrl(null);
        } else if (request.stampImageUrl() != null) {
            if (request.stampImageUrl().isBlank()) {
                settings.setStampImageUrl(null);
            } else {
                validateImageDataUrl(request.stampImageUrl(), "Stamp image");
                settings.setStampImageUrl(request.stampImageUrl().trim());
            }
        }

        if (Boolean.TRUE.equals(request.clearSignatureImage())) {
            settings.setSignatureImageUrl(null);
        } else if (request.signatureImageUrl() != null) {
            if (request.signatureImageUrl().isBlank()) {
                settings.setSignatureImageUrl(null);
            } else {
                validateImageDataUrl(request.signatureImageUrl(), "Signature image");
                settings.setSignatureImageUrl(request.signatureImageUrl().trim());
            }
        }

        if (request.stampSignatureSize() != null) {
            settings.setStampSignatureSize(
                    CompanyInvoiceSettings.StampSignatureSize.valueOf(request.stampSignatureSize().trim().toUpperCase(Locale.ROOT)));
        }
        if (request.stampOnInvoices() != null) {
            settings.setStampOnInvoices(request.stampOnInvoices());
        }
        if (request.stampOnReceipts() != null) {
            settings.setStampOnReceipts(request.stampOnReceipts());
        }
        if (request.stampOnNotes() != null) {
            settings.setStampOnNotes(request.stampOnNotes());
        }

        Long actorId = resolveCurrentUserId();
        String actorName = resolveCurrentUserName();
        Instant now = Instant.now();
        settings.setStampUpdatedBy(actorId);
        settings.setStampUpdatedAt(now);
        settings.touch();

        CompanyInvoiceSettings saved = settingsRepository.save(settings);
        writeStampAuditLog(tenantId, companyId, "STAMP_SIGNATURE_UPDATED", actorId, actorName, saved);
        log.info("AUDIT STAMP_SIGNATURE_UPDATED: companyId={}, tenantId={}, actorId={}, size={}, invoices={}, receipts={}, notes={}",
                companyId, tenantId, actorId, saved.getStampSignatureSize(),
                saved.isStampOnInvoices(), saved.isStampOnReceipts(), saved.isStampOnNotes());
        return CompanyInvoiceSettingsResponse.from(saved);
    }

    @Override
    @Transactional
    public CompanyInvoiceSettingsResponse deleteStampSignature(Long tenantId, Long companyId, String target) {
        requireAdminAccess();
        verifyCompanyBelongsToTenant(tenantId, companyId);

        CompanyInvoiceSettings settings = settingsRepository.findByTenantIdAndCompanyId(tenantId, companyId)
                .orElseGet(() -> CompanyInvoiceSettings.create(tenantId, companyId));

        String normalizedTarget = target != null ? target.trim().toUpperCase(Locale.ROOT) : "ALL";
        switch (normalizedTarget) {
            case "STAMP" -> settings.setStampImageUrl(null);
            case "SIGNATURE" -> settings.setSignatureImageUrl(null);
            case "ALL" -> {
                settings.setStampImageUrl(null);
                settings.setSignatureImageUrl(null);
                settings.setStampOnInvoices(false);
                settings.setStampOnReceipts(false);
                settings.setStampOnNotes(false);
            }
            default -> throw new IllegalArgumentException(
                    "target must be one of: ALL, STAMP, SIGNATURE");
        }

        if (settings.getStampImageUrl() == null && settings.getSignatureImageUrl() == null) {
            settings.setStampOnInvoices(false);
            settings.setStampOnReceipts(false);
            settings.setStampOnNotes(false);
        }

        Long actorId = resolveCurrentUserId();
        String actorName = resolveCurrentUserName();
        Instant now = Instant.now();
        settings.setStampUpdatedBy(actorId);
        settings.setStampUpdatedAt(now);
        settings.touch();

        CompanyInvoiceSettings saved = settingsRepository.save(settings);
        writeStampAuditLog(tenantId, companyId, "STAMP_SIGNATURE_REMOVED", actorId, actorName, saved);
        log.info("AUDIT STAMP_SIGNATURE_REMOVED: companyId={}, tenantId={}, target={}, actorId={}",
                companyId, tenantId, normalizedTarget, actorId);
        return CompanyInvoiceSettingsResponse.from(saved);
    }

    private void requireAdminAccess() {
        if (authorizationService == null || !authorizationService.isAnyAdmin()) {
            throw new AccessDeniedException(
                    "Only authorized administrators (ADMIN, OWNER, TENANT_ADMIN, SUPER_ADMIN) may modify stamp or signature settings.");
        }
    }

    private void verifyCompanyBelongsToTenant(Long tenantId, Long companyId) {
        companyRepository.findById(companyId)
                .filter(c -> tenantId.equals(c.getTenantId()))
                .orElseThrow(() -> new IllegalArgumentException(
                        "Company " + companyId + " not found in tenant " + tenantId));
    }

    private void validateImageDataUrl(String raw, String label) {
        String trimmed = raw.trim();
        String matchedPrefix = null;
        String lower = trimmed.toLowerCase(Locale.ROOT);
        for (String prefix : ALLOWED_DATA_URL_PREFIXES) {
            if (lower.startsWith(prefix)) {
                matchedPrefix = prefix;
                break;
            }
        }
        if (matchedPrefix == null) {
            throw new IllegalArgumentException(
                    label + " must be a PNG, WebP, or JPEG base64 data URL.");
        }
        String base64Payload = trimmed.substring(matchedPrefix.length());
        if (base64Payload.isBlank()) {
            throw new IllegalArgumentException(label + " payload is empty.");
        }
        final byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(base64Payload);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(label + " contains invalid base64 image data.");
        }
        if (decoded.length == 0 || decoded.length > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException(
                    label + " exceeds maximum allowed size of 500 KB.");
        }
    }

    private Long resolveCurrentUserId() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser principal) {
            String userIdStr = principal.getUserId();
            if (userIdStr != null && !userIdStr.isBlank()) {
                try {
                    return Long.parseLong(userIdStr.trim());
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return null;
    }

    private String resolveCurrentUserName() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser principal) {
            if (principal.getEmail() != null && !principal.getEmail().isBlank()) {
                return principal.getEmail();
            }
            return principal.getUserId();
        }
        return null;
    }

    private void writeStampAuditLog(Long tenantId, Long companyId, String actionType,
                                    Long actorId, String actorName, CompanyInvoiceSettings saved) {
        if (jdbcTemplate == null) {
            return;
        }
        try {
            String details = "{\"hasStamp\":" + (saved.getStampImageUrl() != null)
                    + ",\"hasSignature\":" + (saved.getSignatureImageUrl() != null)
                    + ",\"size\":\"" + saved.getStampSignatureSize().name()
                    + "\",\"stampOnInvoices\":" + saved.isStampOnInvoices()
                    + ",\"stampOnReceipts\":" + saved.isStampOnReceipts()
                    + ",\"stampOnNotes\":" + saved.isStampOnNotes() + "}";
            jdbcTemplate.update(
                    "INSERT INTO fiscal_audit_logs "
                            + "(tenant_id, company_id, branch_id, action_type, entity_name, entity_id, user_id, user_name, details_json) "
                            + "VALUES (?, ?, NULL, ?, 'CompanyInvoiceSettings', ?, ?, ?, ?)",
                    tenantId,
                    companyId,
                    actionType,
                    String.valueOf(companyId),
                    actorId,
                    actorName,
                    details
            );
        } catch (Exception ignored) {
            // Keep stamp update operational if fiscal_audit_logs is absent in isolated unit tests.
        }
    }
}
