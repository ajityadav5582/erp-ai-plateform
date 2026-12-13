package com.erp.platform.identity.application;

import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.identity.application.security.JwtAuthenticatedUser;
import com.erp.platform.security.context.DefaultSecurityContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TenantAdminAccessBoundaryTest {

    private final DefaultSecurityContext securityContext = new DefaultSecurityContext();
    private final BusinessContextAccessor businessContext = new BusinessContextAccessor();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    void tenantAdminHasAllBusinessPermissionsWithinOnboardingTenant() {
        JwtAuthenticatedUser user = new JwtAuthenticatedUser(
                "1", "admin", "admin@t4.com", "Tenant Admin",
                4L, Set.of("TENANT_ADMIN"), Set.of()
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        user, null, List.of(new SimpleGrantedAuthority("ROLE_TENANT_ADMIN"))));
        TenantContext.setTenantId("4");

        assertThat(securityContext.hasPermission("WAREHOUSE_CREATE")).isTrue();
        assertThat(securityContext.hasAnyPermission("POS_ACCESS", "FINANCE_POST")).isTrue();
        assertThat(securityContext.hasAllPermissions("WAREHOUSE_CREATE", "POS_REGISTER_CREATE")).isTrue();
        assertThat(businessContext.hasPermission("WAREHOUSE_CREATE")).isTrue();
        assertThat(businessContext.getTenantId()).isEqualTo(4L);
    }

    @Test
    void standardUserWithoutExplicitPermissionRemainsDenied() {
        JwtAuthenticatedUser user = new JwtAuthenticatedUser(
                "9", "clerk", "clerk@t4.com", "Branch Clerk",
                4L, Set.of("CASHIER"), Set.of("POS_SCAN")
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        user, null, List.of(new SimpleGrantedAuthority("ROLE_CASHIER"))));

        assertThat(securityContext.hasPermission("POS_SCAN")).isTrue();
        assertThat(securityContext.hasPermission("WAREHOUSE_CREATE")).isFalse();
        assertThat(securityContext.hasAnyPermission("WAREHOUSE_CREATE", "FINANCE_POST")).isFalse();
        assertThat(businessContext.hasPermission("WAREHOUSE_CREATE")).isFalse();
    }
}
