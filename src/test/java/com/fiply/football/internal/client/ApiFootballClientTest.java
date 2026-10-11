package com.fiply.football.internal.client;

import com.fiply.football.internal.client.config.ApiFootballProperties;
import com.fiply.football.internal.client.exception.ApiFootballAccessException;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.client.exception.ApiFootballRateLimitException;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ApiFootballClientTest {

    private static final ParameterizedTypeReference<ApiResponse<List<String>>> LIST_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final RestClient.Builder builder = RestClient.builder().baseUrl("https://api.test");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

    private ApiFootballClient client(int maxPages) {
        ApiFootballProperties properties =
                new ApiFootballProperties("key", "https://api.test", null, null, maxPages, Duration.ZERO);
        return new ApiFootballClient(builder.build(), properties);
    }

    private static String page(int current, int total, String... items) {
        String response = String.join(",", List.of(items).stream().map(item -> "\"" + item + "\"").toList());
        return """
                {"get":"teams","paging":{"current":%d,"total":%d},"results":%d,"response":[%s]}
                """.formatted(current, total, items.length, response);
    }

    private static MultiValueMap<String, String> query() {
        MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
        query.add("league", "1001");
        return query;
    }

    @Test
    void getAllPages_followsEveryPageAndKeepsTheOriginalQuery() {
        server.expect(requestTo("https://api.test/teams?league=1001"))
                .andRespond(withSuccess(page(1, 3, "a", "b"), MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.test/teams?league=1001&page=2"))
                .andRespond(withSuccess(page(2, 3, "c"), MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.test/teams?league=1001&page=3"))
                .andRespond(withSuccess(page(3, 3, "d"), MediaType.APPLICATION_JSON));

        List<String> all = client(20).getAllPages("/teams", query(), LIST_TYPE);

        assertThat(all).containsExactly("a", "b", "c", "d");
        server.verify();
    }

    @Test
    void get_noContentIsAnEmptyResultNotAFailure() {
        server.expect(requestTo("https://api.test/teams?league=1001"))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        ApiResponse<List<String>> response = client(20).get("/teams", query(), LIST_TYPE);

        assertThat(response.response()).isNull();
        assertThat(response.hasErrors()).isFalse();
        server.verify();
    }

    @Test
    void getAllPages_noContentYieldsAnEmptyListWithoutFollowingPages() {
        server.expect(requestTo("https://api.test/teams?league=1001"))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        assertThat(client(20).getAllPages("/teams", query(), LIST_TYPE)).isEmpty();
        server.verify();
    }

    @Test
    void getAllPages_singlePage_callsTheApiOnce() {
        server.expect(requestTo("https://api.test/teams?league=1001"))
                .andRespond(withSuccess(page(1, 1, "a"), MediaType.APPLICATION_JSON));

        assertThat(client(20).getAllPages("/teams", query(), LIST_TYPE)).containsExactly("a");
        server.verify();
    }

    @Test
    void getAllPages_firstRequestCarriesNoPageParameterBecauseFixturesRejectsIt() {
        server.expect(requestTo("https://api.test/fixtures"))
                .andRespond(withSuccess(page(1, 2, "a"), MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.test/fixtures?page=2"))
                .andRespond(withSuccess(page(2, 2, "b"), MediaType.APPLICATION_JSON));

        assertThat(client(20).getAllPages("/fixtures", null, LIST_TYPE)).containsExactly("a", "b");
        server.verify();
    }

    @Test
    void getAllPages_stopsAtMaxPages() {
        server.expect(requestTo("https://api.test/teams?league=1001"))
                .andRespond(withSuccess(page(1, 99, "a"), MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.test/teams?league=1001&page=2"))
                .andRespond(withSuccess(page(2, 99, "b"), MediaType.APPLICATION_JSON));

        assertThat(client(2).getAllPages("/teams", query(), LIST_TYPE)).containsExactly("a", "b");
        server.verify();
    }

    @Test
    void getAllPages_missingPagingBlock_doesNotLoop() {
        server.expect(requestTo("https://api.test/teams?league=1001"))
                .andRespond(withSuccess("{\"get\":\"teams\",\"response\":[\"a\"]}", MediaType.APPLICATION_JSON));

        assertThat(client(20).getAllPages("/teams", query(), LIST_TYPE)).containsExactly("a");
        server.verify();
    }

    @Test
    void get_rateLimited_throwsRateLimitException() {
        server.expect(requestTo("https://api.test/teams?league=1001"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> client(20).get("/teams", query(), LIST_TYPE))
                .isInstanceOf(ApiFootballRateLimitException.class);
    }

    @Test
    void get_serverError_throwsApiFootballException() {
        server.expect(requestTo("https://api.test/teams?league=1001"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> client(20).get("/teams", query(), LIST_TYPE))
                .isInstanceOf(ApiFootballException.class)
                .isNotInstanceOf(ApiFootballRateLimitException.class);
    }

    private static String errorEnvelope(String key, String message) {
        return """
                {"get":"teams","errors":{"%s":"%s"},"results":0,"response":[]}
                """.formatted(key, message);
    }

    @Test
    void get_badKeyArrivesAsHttp200_andStopsTheRunInsteadOfBeingRetried() {
        server.expect(requestTo("https://api.test/teams?league=1001"))
                .andRespond(withSuccess(errorEnvelope("token", "Error/Missing application key."),
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client(20).get("/teams", query(), LIST_TYPE))
                .isInstanceOf(ApiFootballAccessException.class)
                .isInstanceOf(ApiFootballBackoffException.class)
                .hasMessageContaining("Error/Missing application key.");
    }

    @Test
    void get_quotaErrorInBody_isTreatedAsARateLimitNotAGenericFailure() {
        server.expect(requestTo("https://api.test/teams?league=1001"))
                .andRespond(withSuccess(errorEnvelope("requests", "You have reached the request limit for the day"),
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client(20).get("/teams", query(), LIST_TYPE))
                .isInstanceOf(ApiFootballRateLimitException.class);
    }

    @Test
    void get_rateLimitKeyIsMatchedRegardlessOfCase() {
        server.expect(requestTo("https://api.test/teams?league=1001"))
                .andRespond(withSuccess(errorEnvelope("rateLimit", "Too many requests."),
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client(20).get("/teams", query(), LIST_TYPE))
                .isInstanceOf(ApiFootballRateLimitException.class);
    }

    @Test
    void get_unrelatedErrorStaysGenericSoTheRunKeepsGoing() {
        server.expect(requestTo("https://api.test/teams?league=1001"))
                .andRespond(withSuccess(errorEnvelope("endpoint", "This endpoint does not exist."),
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client(20).get("/teams", query(), LIST_TYPE))
                .isInstanceOf(ApiFootballException.class)
                .isNotInstanceOf(ApiFootballBackoffException.class);
    }

    @Test
    void get_emptyErrorsArrayIsNotAFailure() {
        server.expect(requestTo("https://api.test/teams?league=1001"))
                .andRespond(withSuccess("{\"get\":\"teams\",\"errors\":[],\"results\":1,\"response\":[\"a\"]}",
                        MediaType.APPLICATION_JSON));

        assertThat(client(20).get("/teams", query(), LIST_TYPE).response()).containsExactly("a");
        server.verify();
    }
}
