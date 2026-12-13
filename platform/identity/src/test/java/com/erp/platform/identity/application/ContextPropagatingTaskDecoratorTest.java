package com.erp.platform.identity.application;

import com.erp.platform.common.context.RequestContext;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.TenantContext;
import com.erp.platform.security.async.ContextPropagatingTaskDecorator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class ContextPropagatingTaskDecoratorTest {

    @AfterEach
    void cleanup() {
        TenantContext.clear();
        RequestContext.clear();
        BranchContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void propagatesAndRestoresBranchTenantRequestAndSecurityContext() throws Exception {
        TenantContext.setTenantId("11");
        RequestContext.setTenantId("11");
        RequestContext.setCompanyId("22");
        BranchContext.setScope(new BranchContext.BranchScope(33L, Set.of(33L), false));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("cashier", null, List.of()));

        ContextPropagatingTaskDecorator decorator = new ContextPropagatingTaskDecorator();
        AtomicReference<Long> capturedBranch = new AtomicReference<>();
        AtomicReference<String> capturedCompany = new AtomicReference<>();
        AtomicReference<String> capturedTenant = new AtomicReference<>();
        AtomicReference<String> capturedPrincipal = new AtomicReference<>();

        Runnable decorated = decorator.decorate(() -> {
            capturedBranch.set(BranchContext.getBranchId());
            capturedCompany.set(RequestContext.getCompanyId());
            capturedTenant.set(TenantContext.getTenantId());
            capturedPrincipal.set((String) SecurityContextHolder.getContext().getAuthentication().getPrincipal());
        });

        Thread worker = new Thread(decorated);
        worker.start();
        worker.join();

        assertThat(capturedBranch.get()).isEqualTo(33L);
        assertThat(capturedCompany.get()).isEqualTo("22");
        assertThat(capturedTenant.get()).isEqualTo("11");
        assertThat(capturedPrincipal.get()).isEqualTo("cashier");

        // Parent thread remains intact
        assertThat(BranchContext.getBranchId()).isEqualTo(33L);
        assertThat(RequestContext.getCompanyId()).isEqualTo("22");
    }
}
