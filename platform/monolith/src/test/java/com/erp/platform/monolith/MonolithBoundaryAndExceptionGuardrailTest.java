package com.erp.platform.monolith;

import com.erp.platform.common.exception.BaseApiException;
import com.erp.platform.common.exception.ErpException;
import com.erp.platform.identity.application.BranchScopeGuard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.data.repository.Repository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lightweight monolith architecture guardrails enforcing module isolation,
 * branch-guard wiring, and REST exception mappings without requiring Modulith strict mode.
 */
@SpringBootTest(classes = ErpMonolithApplication.class)
@ActiveProfiles("test")
class MonolithBoundaryAndExceptionGuardrailTest {

    private static final Pattern BUSINESS_MODULE_PATTERN = Pattern.compile("^com\\.erp\\.business\\.([^.]+)\\..*");

    /**
     * Intentionally unmapped legacy/internal RuntimeExceptions documented in codebases
     * (never add new entries here; new domain exceptions must extend BaseApiException).
     */
    private static final Set<String> LEGACY_UNMAPPED_EXCEPTIONS = Set.of(
            "com.erp.platform.security.exception.SecurityException",
            "com.erp.platform.events.EventSerializationException",
            "com.erp.platform.events.serializer.EventSerializer$EventSerializationException",
            "com.erp.platform.common.tenancy.TenantNotFoundException",
            "com.erp.platform.tenant.domain.exception.CannotActivateTenantException",
            "com.erp.platform.tenant.domain.exception.CannotDeactivateTenantException",
            "com.erp.platform.tenant.domain.exception.CannotReactivateTenantException",
            "com.erp.platform.tenant.domain.exception.CannotSuspendTenantException",
            "com.erp.platform.identity.domain.exception.CannotActivateDepartmentException",
            "com.erp.platform.identity.domain.exception.CannotDeactivateDepartmentException",
            "com.erp.platform.identity.domain.exception.CannotDeleteDepartmentException",
            "com.erp.platform.identity.domain.exception.DepartmentHasAssignedUsersException",
            "com.erp.platform.identity.domain.exception.DepartmentHasChildDepartmentsException",
            "com.erp.platform.identity.domain.exception.CannotMoveDepartmentException",
            "com.erp.platform.identity.domain.exception.CircularDepartmentHierarchyException",
            "com.erp.platform.identity.domain.exception.DuplicateDepartmentCodeException",
            "com.erp.platform.identity.domain.exception.DuplicateDepartmentNameException",
            "com.erp.platform.identity.domain.exception.PermissionOperationException",
            "com.erp.platform.identity.domain.exception.CannotDeletePermissionException",
            "com.erp.platform.identity.domain.exception.DuplicatePermissionCodeException"
    );

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    @DisplayName("Business modules do not inject Spring Data repositories belonging to another business module")
    void businessBeansDoNotInjectCrossModuleRepositories() {
        List<String> violations = new ArrayList<>();

        for (String beanName : applicationContext.getBeanDefinitionNames()) {
            if (!applicationContext.isSingleton(beanName)) {
                continue;
            }
            Object bean = applicationContext.getBean(beanName);
            Class<?> targetClass = AopProxyUtils.ultimateTargetClass(bean);
            String ownerModule = extractBusinessModule(targetClass.getName());
            if (ownerModule == null) {
                continue;
            }

            ReflectionUtils.doWithFields(targetClass, field -> {
                Class<?> fieldType = field.getType();
                if (!Repository.class.isAssignableFrom(fieldType)) {
                    return;
                }
                String repoModule = extractBusinessModule(fieldType.getName());
                if (repoModule != null && !repoModule.equals(ownerModule)) {
                    violations.add(targetClass.getSimpleName() + " (" + ownerModule + ") -> "
                            + fieldType.getSimpleName() + " (" + repoModule + ")");
                }
            });
        }

        assertThat(violations)
                .as("Cross-module Spring Data repository injections")
                .isEmpty();
    }

    @Test
    @DisplayName("Key branch-scoped modules wire BranchScopeGuard into active beans")
    void branchScopedModulesHaveWiredBranchScopeGuard() {
        Set<String> guardedModules = new HashSet<>();

        for (String beanName : applicationContext.getBeanDefinitionNames()) {
            if (!applicationContext.isSingleton(beanName)) {
                continue;
            }
            Object bean = applicationContext.getBean(beanName);
            Class<?> targetClass = AopProxyUtils.ultimateTargetClass(bean);
            String module = extractBusinessModule(targetClass.getName());
            if (module == null) {
                continue;
            }

            ReflectionUtils.doWithFields(targetClass, field -> {
                if (BranchScopeGuard.class.isAssignableFrom(field.getType())) {
                    guardedModules.add(module);
                }
            });
        }

        assertThat(guardedModules)
                .as("Business modules wired with BranchScopeGuard")
                .contains("inventory", "procurement", "sales", "pos", "finance", "reports");
    }

    @Test
    @DisplayName("No concrete business/platform RuntimeException is left unmapped silently")
    void allConcreteDomainRuntimeExceptionsHaveAdviceMappings() throws ClassNotFoundException {
        Set<Class<?>> handledByAdvice = collectHandledExceptionTypes();

        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(RuntimeException.class));

        List<String> unmapped = new ArrayList<>();
        for (String basePackage : List.of("com.erp.business", "com.erp.platform", "com.erpai.integration")) {
            for (BeanDefinition bd : scanner.findCandidateComponents(basePackage)) {
                String className = bd.getBeanClassName();
                if (className == null || className.contains("Test") || LEGACY_UNMAPPED_EXCEPTIONS.contains(className)) {
                    continue;
                }
                Class<?> exClass = Class.forName(className);
                if (Modifier.isAbstract(exClass.getModifiers())) {
                    continue;
                }
                boolean mapped = BaseApiException.class.isAssignableFrom(exClass)
                        || ErpException.class.isAssignableFrom(exClass)
                        || handledByAdvice.stream().anyMatch(h -> h.isAssignableFrom(exClass));
                if (!mapped) {
                    unmapped.add(className);
                }
            }
        }

        assertThat(unmapped)
                .as("Concrete RuntimeExceptions without BaseApiException/ErpException or @ExceptionHandler mapping")
                .isEmpty();
    }

    private Set<Class<?>> collectHandledExceptionTypes() {
        Set<Class<?>> handled = new HashSet<>();
        Map<String, Object> advices = applicationContext.getBeansWithAnnotation(RestControllerAdvice.class);
        for (Object advice : advices.values()) {
            Class<?> adviceClass = AopProxyUtils.ultimateTargetClass(advice);
            for (Method method : ReflectionUtils.getAllDeclaredMethods(adviceClass)) {
                ExceptionHandler annotation = method.getAnnotation(ExceptionHandler.class);
                if (annotation == null) {
                    continue;
                }
                for (Class<? extends Throwable> type : annotation.value()) {
                    if (!Throwable.class.equals(type) && !Exception.class.equals(type) && !RuntimeException.class.equals(type)) {
                        handled.add(type);
                    }
                }
                if (annotation.value().length == 0) {
                    Arrays.stream(method.getParameterTypes())
                            .filter(Throwable.class::isAssignableFrom)
                            .filter(t -> !Throwable.class.equals(t) && !Exception.class.equals(t) && !RuntimeException.class.equals(t))
                            .forEach(handled::add);
                }
            }
        }
        return handled;
    }

    private static String extractBusinessModule(String className) {
        Matcher m = BUSINESS_MODULE_PATTERN.matcher(className);
        return m.matches() ? m.group(1) : null;
    }
}
