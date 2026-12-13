package com.erp.platform.monolith.config;

import com.erp.platform.identity.application.BranchScopeGuard;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class BranchScopeWiringVerifierTest {

    @Test
    void throwsWhenBranchScopeGuardIsMissing() {
        AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext();
        ctx.refresh();

        BranchScopeWiringVerifier verifier = new BranchScopeWiringVerifier(
                ctx, ctx.getBeanProvider(BranchScopeGuard.class));

        assertThatThrownBy(verifier::afterSingletonsInstantiated)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BranchScopeGuard bean is missing");
        ctx.close();
    }

    @Test
    void throwsWhenServiceDeclaresUnwiredBranchScopeGuardField() {
        AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext();
        DefaultListableBeanFactory bf = ctx.getDefaultListableBeanFactory();
        bf.registerSingleton("branchScopeGuard", mock(BranchScopeGuard.class));
        bf.registerSingleton("unwiredService", new DummyGuardedBean(null));
        ctx.refresh();

        BranchScopeWiringVerifier verifier = new BranchScopeWiringVerifier(
                ctx, ctx.getBeanProvider(BranchScopeGuard.class));

        assertThatThrownBy(verifier::afterSingletonsInstantiated)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DummyGuardedBean.branchScopeGuard");
        ctx.close();
    }

    @Test
    void passesWhenAllGuardedBeansHaveBranchScopeGuardWired() {
        BranchScopeGuard guard = mock(BranchScopeGuard.class);
        AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext();
        DefaultListableBeanFactory bf = ctx.getDefaultListableBeanFactory();
        bf.registerSingleton("branchScopeGuard", guard);
        bf.registerSingleton("wiredService", new DummyGuardedBean(guard));
        ctx.refresh();

        BranchScopeWiringVerifier verifier = new BranchScopeWiringVerifier(
                ctx, ctx.getBeanProvider(BranchScopeGuard.class));

        assertThatCode(verifier::afterSingletonsInstantiated).doesNotThrowAnyException();
        ctx.close();
    }

    static class DummyGuardedBean {
        private final BranchScopeGuard branchScopeGuard;

        DummyGuardedBean(BranchScopeGuard branchScopeGuard) {
            this.branchScopeGuard = branchScopeGuard;
        }
    }
}
