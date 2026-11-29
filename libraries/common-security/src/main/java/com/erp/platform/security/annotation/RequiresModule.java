package com.erp.platform.security.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Enforces company-level module subscription at the controller/service boundary.
 *
 * <p>Example: {@code @RequiresModule("POS")}, {@code @RequiresModule("PROCUREMENT")}
 * If the active company has not subscribed to/enabled the module in {@code Company.enabled_modules},
 * an {@link org.springframework.security.access.AccessDeniedException} (HTTP 403) is thrown.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Inherited
@Documented
public @interface RequiresModule {

    /**
     * Business module name(s) required to access this endpoint (e.g. "POS", "PROCUREMENT", "FINANCE", "INVENTORY", "SALES").
     * If multiple are listed, any matching active module grants access.
     */
    String[] value();
}

