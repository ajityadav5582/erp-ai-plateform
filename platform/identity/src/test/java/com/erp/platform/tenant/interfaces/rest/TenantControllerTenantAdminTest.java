package com.erp.platform.tenant.interfaces.rest;

import com.erp.platform.identity.application.AuthorizationService;
import com.erp.platform.identity.application.CurrentTenantProvider;
import com.erp.platform.identity.domain.exception.UnauthorizedException;
import com.erp.platform.tenant.application.CreateTenantCommandHandler;
import com.erp.platform.tenant.application.CreateTenantRequest;
import com.erp.platform.tenant.application.DeleteTenantCommandHandler;
import com.erp.platform.tenant.application.GetTenantQueryHandler;
import com.erp.platform.tenant.application.ListTenantsQueryHandler;
import com.erp.platform.tenant.application.TenantResponse;
import com.erp.platform.tenant.application.UpdateTenantCommandHandler;
import com.erp.platform.tenant.application.UpdateTenantRequest;
import com.erp.platform.tenant.domain.TenantStatus;
import com.erp.platform.tenant.infrastructure.persistence.TenantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TenantControllerTenantAdminTest {

    @Mock private CreateTenantCommandHandler createHandler;
    @Mock private GetTenantQueryHandler getHandler;
    @Mock private ListTenantsQueryHandler listHandler;
    @Mock private UpdateTenantCommandHandler updateHandler;
    @Mock private DeleteTenantCommandHandler deleteHandler;
    @Mock private TenantRepository tenantRepository;
    @Mock private AuthorizationService authorizationService;
    @Mock private CurrentTenantProvider currentTenantProvider;

    private TenantController controller;

    @BeforeEach
    void setUp() {
        controller = new TenantController(
                createHandler, getHandler, listHandler, updateHandler, deleteHandler, tenantRepository);
        controller.setAuthorizationService(authorizationService);
        controller.setCurrentTenantProvider(currentTenantProvider);
    }

    @Test
    void tenantAdminCanListAndReadAndUpdateOnlyOwnOnboardingTenant() {
        TenantResponse ownTenant = sampleTenant(4L);
        when(authorizationService.isSuperAdmin()).thenReturn(false);
        when(currentTenantProvider.getCurrentTenantId()).thenReturn(4L);
        when(getHandler.handle(4L)).thenReturn(ownTenant);

        Page<TenantResponse> listed = controller.listTenants(null, PageRequest.of(0, 20)).getBody();
        assertThat(listed).isNotNull();
        assertThat(listed.getContent()).containsExactly(ownTenant);

        assertThat(controller.getTenant(4L).getBody()).isEqualTo(ownTenant);

        UpdateTenantRequest req = mock(UpdateTenantRequest.class);
        when(updateHandler.handle(4L, req)).thenReturn(ownTenant);
        assertThat(controller.updateTenant(4L, req).getBody()).isEqualTo(ownTenant);
    }

    @Test
    void tenantAdminCannotReadOrModifyAnotherTenant() {
        when(authorizationService.isSuperAdmin()).thenReturn(false);
        when(currentTenantProvider.getCurrentTenantId()).thenReturn(4L);

        assertThatThrownBy(() -> controller.getTenant(9L))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> controller.updateTenant(9L, mock(UpdateTenantRequest.class)))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void tenantAdminCannotCreateDeleteOrSuspendTenants() {
        doThrow(UnauthorizedException.forRole("SUPER_ADMIN"))
                .when(authorizationService).requireSuperAdmin();

        assertThatThrownBy(() -> controller.createTenant(mock(CreateTenantRequest.class), UriComponentsBuilder.newInstance()))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> controller.deleteTenant(4L))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> controller.suspendTenant(4L))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void superAdminCanListAllTenantsAcrossPlatform() {
        when(authorizationService.isSuperAdmin()).thenReturn(true);
        Page<TenantResponse> all = new PageImpl<>(List.of(sampleTenant(1L), sampleTenant(4L)));
        when(listHandler.handle(null, PageRequest.of(0, 20))).thenReturn(all);

        Page<TenantResponse> result = controller.listTenants(null, PageRequest.of(0, 20)).getBody();
        assertThat(result).isNotNull();
        assertThat(result.getContent()).hasSize(2);
        verify(listHandler).handle(null, PageRequest.of(0, 20));
    }

    private TenantResponse sampleTenant(Long id) {
        return TenantResponse.builder()
                .id(id)
                .tenantCode("T-" + id)
                .legalName("Tenant " + id)
                .displayName("Tenant " + id)
                .email("t" + id + "@example.com")
                .phone("9800000000")
                .status(TenantStatus.ACTIVE.name())
                .isolationStrategy("SCHEMA_PER_TENANT")
                .build();
    }
}
