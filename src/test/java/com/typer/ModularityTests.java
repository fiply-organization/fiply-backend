package com.typer;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class ModularityTests {

    static final ApplicationModules modules = ApplicationModules.of(TyperApplication.class);

    @Test
    void verifiesModularStructure() {
        assertThatCode(modules::verify)
                .as("Borders of modules are untouchable.")
                .doesNotThrowAnyException();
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
