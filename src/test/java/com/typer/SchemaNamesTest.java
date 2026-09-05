package com.typer;

import io.swagger.v3.oas.annotations.media.Schema;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SchemaNamesTest {

    @Test
    void noTwoDocumentedTypesClaimTheSameSchemaName() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Schema.class));

        Map<String, List<String>> byName = new LinkedHashMap<>();
        for (BeanDefinition definition : scanner.findCandidateComponents("com.typer")) {
            Class<?> documented = Class.forName(definition.getBeanClassName());
            byName.computeIfAbsent(schemaName(documented), name -> new ArrayList<>())
                    .add(documented.getName());
        }

        Map<String, List<String>> clashes = new LinkedHashMap<>();
        byName.forEach((name, owners) -> {
            if (owners.size() > 1) {
                clashes.put(name, owners);
            }
        });
        assertThat(clashes)
                .as("springdoc keys components by simple class name, so two nested records called Row end "
                        + "up as one schema and the loser is silently replaced: the document then hands a "
                        + "generated client the wrong type without failing anything. Give one of them "
                        + "@Schema(name = ...)")
                .isEmpty();
    }

    private static String schemaName(Class<?> documented) {
        Schema annotation = documented.getAnnotation(Schema.class);
        return annotation == null || annotation.name().isEmpty()
                ? documented.getSimpleName()
                : annotation.name();
    }
}
