package com.erp.platform.monolith;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ErpModulithArchitectureTest {

    @Test
    void printModularStructure() {
        ApplicationModules modules = ApplicationModules.of(ErpMonolithApplication.class);
        modules.forEach(module -> System.out.println("Discovered Module: " + module.getName()));
    }
}

