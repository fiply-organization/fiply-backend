package com.fiply.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class ComposeEnvironmentTest {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([A-Z][A-Z0-9_]*)");
    private static final Pattern ENTRY = Pattern.compile("^ {6}([A-Z][A-Z0-9_]*):", Pattern.MULTILINE);

    private static String backendEnvironment() throws IOException {
        String compose = Files.readString(Path.of("docker-compose.yml"));
        int backend = compose.indexOf("\n  backend:");
        int environment = compose.indexOf("    environment:", backend);
        int end = compose.indexOf("    healthcheck:", environment);
        assertThat(backend).isPositive();
        assertThat(environment).isGreaterThan(backend);
        assertThat(end).isGreaterThan(environment);
        return compose.substring(environment, end);
    }

    private static Set<String> names(Pattern pattern, String text) {
        Set<String> names = new TreeSet<>();
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }

    @Test
    void theBackendContainerGetsEveryVariableTheApplicationReads() throws IOException {
        Set<String> read = names(PLACEHOLDER, Files.readString(Path.of("src/main/resources/application.yaml")));
        Set<String> passed = names(ENTRY, backendEnvironment());

        assertThat(passed)
                .as("a variable missing from the backend's environment in docker-compose.yml never reaches the "
                        + "container, so setting it in .env does nothing; list it there, bare (NAME:) to keep the "
                        + "application.yaml default")
                .containsAll(read);
    }
}
