package com.erpai.integration.payment;

import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.shared.payment.PaymentMode;
import com.erp.platform.shared.payment.PaymentProviderType;
import com.erp.platform.shared.payment.PaymentQrMode;
import com.erpai.integration.ird.adapter.out.crypto.AesGcmCryptoAdapter;
import com.erpai.integration.payment.adapter.in.web.dto.PaymentConfigResponse;
import com.erpai.integration.payment.adapter.in.web.dto.UpsertPaymentConfigRequest;
import com.erpai.integration.payment.adapter.out.persistence.TenantPaymentConfigRepository;
import com.erpai.integration.payment.application.PaymentConfigService;
import com.erpai.integration.payment.domain.TenantPaymentConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentConfigServiceTest {

    @Mock
    private TenantPaymentConfigRepository configRepository;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private AesGcmCryptoAdapter cryptoAdapter;
    private PaymentConfigService service;

    @BeforeEach
    void setUp() {
        cryptoAdapter = new AesGcmCryptoAdapter("TestPaymentSecretKey123456789012");
        service = new PaymentConfigService(configRepository, cryptoAdapter, List.of());
        service.setJdbcTemplate(jdbcTemplate);
    }

    @Test
    @SuppressWarnings("unchecked")
    void upsertConfig_encryptsSecret_defaultsClearingAccount_andMasksOnRead() {
        when(configRepository.findByTenantIdAndCompanyIdAndBranchIdIsNullAndProvider(1L, 10L, PaymentProviderType.ESEWA))
                .thenReturn(Optional.empty());
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(1L), eq(10L), eq("1021")))
                .thenReturn(List.of(102100L));
        when(configRepository.save(any(TenantPaymentConfig.class))).thenAnswer(inv -> {
            TenantPaymentConfig cfg = inv.getArgument(0);
            cfg.setId(55L);
            return cfg;
        });

        PaymentConfigResponse res = service.upsertConfig(
                1L, 10L,
                new UpsertPaymentConfigRequest(
                        null,
                        PaymentProviderType.ESEWA,
                        PaymentMode.SANDBOX,
                        PaymentQrMode.DYNAMIC_API,
                        "EPAYTEST",
                        null,
                        null,
                        "my-super-secret-5678",
                        null,
                        null,
                        null,
                        null,
                        null,
                        true
                ),
                "admin-1");

        ArgumentCaptor<TenantPaymentConfig> savedCaptor = ArgumentCaptor.forClass(TenantPaymentConfig.class);
        verify(configRepository).save(savedCaptor.capture());
        TenantPaymentConfig savedEntity = savedCaptor.getValue();

        assertThat(savedEntity.getEncryptedSecretKey()).isNotBlank();
        assertThat(savedEntity.getEncryptedSecretKey()).isNotEqualTo("my-super-secret-5678");
        assertThat(cryptoAdapter.decrypt(savedEntity.getEncryptedSecretKey())).isEqualTo("my-super-secret-5678");
        assertThat(savedEntity.getClearingAccountId()).isEqualTo(102100L);

        assertThat(res.hasSecretKey()).isTrue();
        assertThat(res.secretKeyMasked()).isEqualTo("••••5678");
        assertThat(res.secretKeyMasked()).doesNotContain("my-super-secret");
        assertThat(res.secretKeyMasked()).doesNotContain(savedEntity.getEncryptedSecretKey());
    }

    @Test
    @SuppressWarnings("unchecked")
    void upsertConfig_blankSecretPreservesExistingEncryptedKey_andBankDefaultsTo1020() {
        String existingEncrypted = cryptoAdapter.encrypt("bank-secret-9999");
        TenantPaymentConfig existing = new TenantPaymentConfig();
        existing.setId(77L);
        existing.setTenantId(1L);
        existing.setCompanyId(10L);
        existing.setProvider(PaymentProviderType.BANK_TRANSFER);
        existing.setEncryptedSecretKey(existingEncrypted);

        when(configRepository.findByTenantIdAndCompanyIdAndBranchIdIsNullAndProvider(
                1L, 10L, PaymentProviderType.BANK_TRANSFER))
                .thenReturn(Optional.of(existing));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(1L), eq(10L), eq("1020")))
                .thenReturn(List.of(102000L));
        when(configRepository.save(any(TenantPaymentConfig.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentConfigResponse res = service.upsertConfig(
                1L, 10L,
                new UpsertPaymentConfigRequest(
                        null,
                        PaymentProviderType.BANK_TRANSFER,
                        PaymentMode.LIVE,
                        null,
                        null,
                        null,
                        null,
                        "   ",
                        null,
                        "Himalayan Traders",
                        "019001234567",
                        "Nabil Bank",
                        null,
                        true
                ),
                "admin-1");

        assertThat(existing.getEncryptedSecretKey()).isEqualTo(existingEncrypted);
        assertThat(res.clearingAccountId()).isEqualTo(102000L);
        assertThat(res.hasSecretKey()).isTrue();
        assertThat(res.secretKeyMasked()).isEqualTo("••••9999");
    }

    @Test
    void testConfig_incompleteDynamicConfigThrowsValidationException() {
        TenantPaymentConfig incomplete = new TenantPaymentConfig();
        incomplete.setId(88L);
        incomplete.setTenantId(1L);
        incomplete.setCompanyId(10L);
        incomplete.setProvider(PaymentProviderType.KHALTI);
        incomplete.setQrMode(PaymentQrMode.DYNAMIC_API);

        when(configRepository.findByIdAndTenantIdAndCompanyId(88L, 1L, 10L))
                .thenReturn(Optional.of(incomplete));

        assertThatThrownBy(() -> service.testConfig(1L, 10L, 88L, "admin-1"))
                .isInstanceOf(ValidationException.class);
    }
}
