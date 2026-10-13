package com.fiply.football.internal.client.dto.fixture;

import com.fiply.football.internal.client.ApiResponse;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FixtureDtoJsonTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    private List<FixtureDto> read(String resource) throws IOException {
        try (InputStream input = getClass().getResourceAsStream("/apifootball/" + resource)) {
            return mapper.readValue(input, new TypeReference<ApiResponse<List<FixtureDto>>>() {
            }).response();
        }
    }

    @Test
    void aFixtureAskedForByIdBringsItsEvents() throws IOException {
        FixtureDto fixture = read("fixtures-by-ids.json").getFirst();

        assertThat(fixture.events()).hasSize(6);
        assertThat(fixture.events().getFirst().type()).isEqualTo("Goal");
        assertThat(fixture.events().getFirst().player().id()).isEqualTo(4003L);
    }

    @Test
    void aFixtureFromAListingHasNoEventsRatherThanAnEmptyTimeline() throws IOException {
        assertThat(read("fixtures.json").getFirst().events()).isNull();
    }
}
