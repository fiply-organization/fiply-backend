package com.fiply.football.internal.domain;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class SearchTextTest {

    @Test
    void foldsCaseAndAccentsTheWayAPlayerTypesWithoutThem() {
        assertThat(SearchText.fold("  Łódź ")).isEqualTo("lodz");
        assertThat(SearchText.fold("Szczęsny")).isEqualTo("szczesny");
        assertThat(SearchText.fold("Ødegaard")).isEqualTo("odegaard");
        assertThat(SearchText.fold("Mbappé")).isEqualTo("mbappe");
        assertThat(SearchText.fold(null)).isEmpty();
    }

    @Test
    void theDatabaseFoldsNamesWithTheVeryTableTheSearchUses() throws IOException {
        String migration = Files.readString(Path.of("src/main/resources/db/migration/V3__football.sql"),
                StandardCharsets.UTF_8);
        String expression = "translate(lower(name), '" + SearchText.FROM + "', '" + SearchText.TO + "')";
        assertThat(migration.split(java.util.regex.Pattern.quote(expression), -1))
                .as("players and teams fold their names in a generated column; a letter folded on one side "
                        + "only makes every name containing it unfindable")
                .hasSize(3);
    }
}
