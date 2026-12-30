package com.erpai.integration.payment.application;

import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.shared.payment.PaymentMode;
import com.erp.platform.shared.payment.PaymentProviderType;
import com.erp.platform.shared.payment.PaymentQrMode;
import com.erpai.integration.ird.adapter.out.crypto.AesGcmCryptoAdapter;
import com.erpai.integration.payment.adapter.in.web.dto.PaymentConfigResponse;
import com.erpai.integration.payment.adapter.in.web.dto.UpsertPaymentConfigRequest;
import com.erpai.integration.payment.adapter.out.persistence.TenantPaymentConfigRepository;
import com.erpai.integration.payment.domain.TenantPaymentConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PaymentConfigService {

    private final TenantPaymentConfigRepository configRepository;
    private final AesGcmCryptoAdapter cryptoAdapter;
    private final Map<PaymentProviderType, PaymentProviderStrategy> strategies;

    private JdbcTemplate jdbcTemplate;

    public PaymentConfigService(
            TenantPaymentConfigRepository configRepository,
            AesGcmCryptoAdapter cryptoAdapter,
            List<PaymentProviderStrategy> strategyList) {
        this.configRepository = configRepository;
        this.cryptoAdapter = cryptoAdapter;
        this.strategies = strategyList == null
                ? Map.of()
                : strategyList.stream().collect(Collectors.toMap(
                        PaymentProviderStrategy::providerType,
                        Function.identity(),
                        (a, b) -> a));
    }

    @Autowired(required = false)
    public void setJdbcTemplate(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public List<PaymentConfigResponse> listConfigs(Long tenantId, Long companyId, Long branchId) {
        return configRepository.findByTenantIdAndCompanyIdOrderByBranchIdAscProviderAsc(tenantId, companyId)
                .stream()
                .filter(c -> branchId == null || c.getBranchId() == null || branchId.equals(c.getBranchId()))
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public TenantPaymentConfig getRequiredConfig(Long tenantId, Long companyId, Long configId) {
        return configRepository.findByIdAndTenantIdAndCompanyId(configId, tenantId, companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment configuration", configId));
    }

    @Transactional
    public PaymentConfigResponse upsertConfig(
            Long tenantId, Long companyId, UpsertPaymentConfigRequest request, String actor) {
        if (request == null || request.provider() == null) {
            throw new ValidationException("Payment provider is required");
        }

        Optional<TenantPaymentConfig> existingOpt = request.branchId() != null
                ? configRepository.findByTenantIdAndCompanyIdAndBranchIdAndProvider(
                        tenantId, companyId, request.branchId(), request.provider())
                : configRepository.findByTenantIdAndCompanyIdAndBranchIdIsNullAndProvider(
                        tenantId, companyId, request.provider());

        TenantPaymentConfig config = existingOpt.orElseGet(TenantPaymentConfig::new);
        if (config.getId() == null) {
            config.setTenantId(tenantId);
            config.setCompanyId(companyId);
            config.setBranchId(request.branchId());
            config.setProvider(request.provider());
            config.setCreatedBy(resolveActor(actor));
        }
        config.setUpdatedBy(resolveActor(actor));
        config.setMode(request.mode() != null ? request.mode() : PaymentMode.SANDBOX);
        config.setQrMode(resolveQrMode(request.provider(), request.qrMode()));
        config.setMerchantCode(trimOrNull(request.merchantCode()));
        config.setTerminalId(trimOrNull(request.terminalId()));
        config.setApiUsername(trimOrNull(request.apiUsername()));
        config.setStaticQrPayload(trimOrNull(request.staticQrPayload()));
        config.setBankAccountName(trimOrNull(request.bankAccountName()));
        config.setBankAccountNumber(trimOrNull(request.bankAccountNumber()));
        config.setBankName(trimOrNull(request.bankName()));

        if (request.secretKey() != null && !request.secretKey().isBlank()) {
            config.setEncryptedSecretKey(cryptoAdapter.encrypt(request.secretKey().trim()));
        }

        Long clearingAccountId = request.clearingAccountId() != null
                ? request.clearingAccountId()
                : resolveDefaultClearingAccountId(tenantId, companyId, request.provider());
        config.setClearingAccountId(clearingAccountId);

        if (request.enabled() != null) {
            config.setEnabled(request.enabled());
        }

        TenantPaymentConfig saved = configRepository.save(config);
        return toResponse(saved);
    }

    @Transactional
    public PaymentConfigResponse testConfig(Long tenantId, Long companyId, Long configId, String actor) {
        TenantPaymentConfig config = getRequiredConfig(tenantId, companyId, configId);
        PaymentProviderStrategy strategy = strategies.get(config.getProvider());
        if (strategy != null) {
            strategy.validateConfig(config);
        } else {
            validateBasicConfig(config);
        }
        config.setLastVerifiedAt(Instant.now());
        config.setUpdatedBy(resolveActor(actor));
        TenantPaymentConfig saved = configRepository.save(config);
        return toResponse(saved);
    }

    public PaymentConfigResponse toResponse(TenantPaymentConfig c) {
        boolean hasSecret = c.getEncryptedSecretKey() != null && !c.getEncryptedSecretKey().isBlank();
        return new PaymentConfigResponse(
                c.getId(),
                c.getTenantId(),
                c.getCompanyId(),
                c.getBranchId(),
                c.getProvider(),
                c.getMode(),
                c.getQrMode(),
                c.getMerchantCode(),
                c.getTerminalId(),
                c.getApiUsername(),
                hasSecret,
                hasSecret ? maskSecret(c.getEncryptedSecretKey()) : null,
                c.getStaticQrPayload(),
                c.getBankAccountName(),
                c.getBankAccountNumber(),
                c.getBankName(),
                c.getClearingAccountId(),
                c.isEnabled(),
                c.getLastVerifiedAt(),
                c.getCreatedAt(),
                c.getUpdatedAt()
        );
    }

    private String maskSecret(String encryptedSecret) {
        try {
            String plain = cryptoAdapter.decrypt(encryptedSecret);
            if (plain != null && plain.length() > 4) {
                return "••••" + plain.substring(plain.length() - 4);
            }
        } catch (Exception ignored) {
        }
        return "••••";
    }

    private void validateBasicConfig(TenantPaymentConfig config) {
        if (config.getProvider() == PaymentProviderType.BANK_TRANSFER) {
            if (isBlank(config.getBankAccountNumber()) || isBlank(config.getBankName())) {
                throw new ValidationException("Bank Transfer configuration requires bankName and bankAccountNumber");
            }
            return;
        }
        if (config.getQrMode() == PaymentQrMode.STATIC_QR) {
            if (isBlank(config.getStaticQrPayload()) && isBlank(config.getMerchantCode())) {
                throw new ValidationException("Static QR configuration requires staticQrPayload or merchantCode");
            }
            return;
        }
        if (isBlank(config.getMerchantCode()) && isBlank(config.getApiUsername())) {
            throw new ValidationException("Dynamic API configuration requires merchantCode or apiUsername");
        }
        if (isBlank(config.getEncryptedSecretKey())) {
            throw new ValidationException("Dynamic API configuration requires an encrypted secret key");
        }
    }

    private Long resolveDefaultClearingAccountId(Long tenantId, Long companyId, PaymentProviderType provider) {
        if (jdbcTemplate == null) {
            return null;
        }
        String accountCode = provider == PaymentProviderType.BANK_TRANSFER ? "1020" : "1021";
        try {
            List<Long> ids = jdbcTemplate.query(
                    "SELECT id FROM accounts WHERE tenant_id = ? AND company_id = ? AND code = ? LIMIT 1",
                    (rs, rowNum) -> rs.getLong(1),
                    tenantId, companyId, accountCode);
            return ids.isEmpty() ? null : ids.get(0);
        } catch (DataAccessException ex) {
            return null;
        }
    }

    private static PaymentQrMode resolveQrMode(PaymentProviderType provider, PaymentQrMode requested) {
        if (requested != null) {
            return requested;
        }
        return provider == PaymentProviderType.BANK_TRANSFER
                ? PaymentQrMode.NOT_APPLICABLE
                : PaymentQrMode.DYNAMIC_API;
    }

    private static String trimOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String resolveActor(String actor) {
        return (actor == null || actor.isBlank()) ? "system" : actor;
    }
}
