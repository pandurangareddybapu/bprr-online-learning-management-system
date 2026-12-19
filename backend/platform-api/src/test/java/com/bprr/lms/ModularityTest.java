package com.bprr.lms;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

/** Enforces module boundaries: no cycles, no access to another module's internal packages. Also renders C4/PlantUML docs. */
class ModularityTest {
    static final ApplicationModules MODULES = ApplicationModules.of(LmsApplication.class);

    @Test
    void verifyModuleBoundaries() {
        MODULES.verify();
    }

    @Test
    void writeModuleDocumentation() {
        new Documenter(MODULES).writeModulesAsPlantUml().writeIndividualModulesAsPlantUml().writeModuleCanvases();
    }
}
