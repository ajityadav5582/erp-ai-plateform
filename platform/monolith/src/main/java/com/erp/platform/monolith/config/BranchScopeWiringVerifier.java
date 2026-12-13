package com.erp.platform.monolith.config;

import com.erp.platform.identity.application.BranchScopeGuard;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;
import org.springframework.util.ReflectionUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Fails fast on monolith startup if {@link BranchScopeGuard} is absent or if any
 * ERP singleton bean declaring a {@link BranchScopeGuard} dependency was left unwired.
 */
@Component
public class BranchScopeWiringVerifier implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ObjectProvider<BranchScopeGuard> branchScopeGuardProvider;

    public BranchScopeWiringVerifier(
            ApplicationContext applicationContext,
            ObjectProvider<BranchScopeGuard> branchScopeGuardProvider) {
        this.applicationContext = applicationContext;
        this.branchScopeGuardProvider = branchScopeGuardProvider;
    }

    @Override
    public void afterSingletonsInstantiated() {
        BranchScopeGuard guard = branchScopeGuardProvider.getIfAvailable();
        if (guard == null) {
            throw new IllegalStateException(
                    "Monolith startup blocked: BranchScopeGuard bean is missing from ApplicationContext");
        }

        Set<String> candidateNames = new LinkedHashSet<>(Arrays.asList(applicationContext.getBeanDefinitionNames()));
        if (applicationContext instanceof ConfigurableApplicationContext configurableContext) {
            candidateNames.addAll(Arrays.asList(configurableContext.getBeanFactory().getSingletonNames()));
        }

        List<String> unwiredBeans = new ArrayList<>();
        for (String beanName : candidateNames) {
            if (!applicationContext.isSingleton(beanName)) {
                continue;
            }
            Object bean = applicationContext.getBean(beanName);
            Class<?> targetClass = AopProxyUtils.ultimateTargetClass(bean);
            if (!targetClass.getName().startsWith("com.erp.")) {
                continue;
            }
            Object target = unwrapProxy(bean);
            ReflectionUtils.doWithFields(targetClass, field -> {
                if (BranchScopeGuard.class.isAssignableFrom(field.getType())) {
                    ReflectionUtils.makeAccessible(field);
                    if (ReflectionUtils.getField(field, target) == null) {
                        unwiredBeans.add(targetClass.getSimpleName() + "." + field.getName());
                    }
                }
            });
        }

        if (!unwiredBeans.isEmpty()) {
            throw new IllegalStateException(
                    "Monolith startup blocked: BranchScopeGuard not wired on " + String.join(", ", unwiredBeans));
        }
    }

    private Object unwrapProxy(Object bean) {
        Object current = bean;
        while (AopUtils.isAopProxy(current) && current instanceof org.springframework.aop.framework.Advised advised) {
            try {
                Object next = advised.getTargetSource().getTarget();
                if (next == null || next == current) {
                    break;
                }
                current = next;
            } catch (Exception ex) {
                throw new IllegalStateException("Failed to inspect AOP target for BranchScopeGuard wiring", ex);
            }
        }
        return current;
    }
}
