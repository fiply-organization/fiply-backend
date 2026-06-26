package com.typer;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class ModularityTests {

    static final ApplicationModules modules = ApplicationModules.of(TyperApplication.class);

    @Test
    void verifiesModularStructure() {
        assertDoesNotThrow(() -> {
            modules.verify();
        }, "Borders of modules are untouchable.");
    }

    @Test
    void writesDocumentation() {
        assertDoesNotThrow(() -> {
            new Documenter(modules)
                    .writeModulesAsPlantUml()
                    .writeIndividualModulesAsPlantUml();
        });
    }
}
