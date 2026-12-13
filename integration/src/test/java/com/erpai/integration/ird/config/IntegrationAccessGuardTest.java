package com.erpai.integration.ird.config;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.ForbiddenException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IntegrationAccessGuardTest {

    @Mock
    private BusinessContextAccessor context;

    private IntegrationAccessGuard guard;

    @BeforeEach
    void setUp() {
        guard = new IntegrationAccessGuard(context);
    }

    @Test
    void resolveTenantId_acceptsMatchingOrOmittedTenant() {
        when(context.getTenantId()).thenReturn(7L);

        assertThat(guard.resolveTenantId(null)).isEqualTo(7L);
        assertThat(guard.resolveTenantId(7L)).isEqualTo(7L);
    }

    @Test
    void resolveTenantId_rejectsCrossTenantRequest() {
        when(context.getTenantId()).thenReturn(7L);

        assertThatThrownBy(() -> guard.resolveTenantId(8L))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("tenant");
    }

    @Test
    void requireAuthorizedCompanyId_enforcesSelectedCompanyForNonAdmin() {
        when(context.isAnyAdmin()).thenReturn(false);
        when(context.getCompanyId()).thenReturn(11L);

        assertThat(guard.requireAuthorizedCompanyId(11L)).isEqualTo(11L);
        assertThatThrownBy(() -> guard.requireAuthorizedCompanyId(12L))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("company 12");
    }

    @Test
    void requireAuthorizedCompanyId_allowsAdminAcrossCompaniesWithinTenant() {
        when(context.isAnyAdmin()).thenReturn(true);

        assertThat(guard.requireAuthorizedCompanyId(12L)).isEqualTo(12L);
        assertThatThrownBy(() -> guard.requireAuthorizedCompanyId(0L))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
