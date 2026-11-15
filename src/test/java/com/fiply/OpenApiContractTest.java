package com.fiply;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class OpenApiContractTest {

    private static final Set<String> NOT_RECORDS = Set.of("ProblemDetail");
    private static final Pattern MENTIONS_NULL = Pattern.compile("\\bnull\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern NEVER_NULL = Pattern.compile("\\b(never|not) null\\b", Pattern.CASE_INSENSITIVE);

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;
    JsonNode document;
    JsonNode paths;

    @BeforeEach
    void readTheDocument() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        String body = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        document = new ObjectMapper().readTree(body);
        paths = document.get("paths");
    }

    private void forEachOperation(BiConsumer<String, JsonNode> visitor) {
        paths.properties().forEach(path -> path.getValue().properties().forEach(operation ->
                visitor.accept(operation.getKey().toUpperCase(Locale.ROOT) + " " + path.getKey(),
                        operation.getValue())));
    }

    private boolean demandsAToken(String path, String method) {
        JsonNode operation = paths.get(path).get(method);
        assertThat(operation).as("no %s %s in the document", method, path).isNotNull();
        return operation.has("security")
                ? !operation.get("security").isEmpty()
                : true;
    }

    private List<String> mediaTypesOf(JsonNode content, String what) {
        assertThat(content).as("no content for %s", what).isNotNull();
        List<String> names = new ArrayList<>();
        content.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private List<String> responseMediaTypes(String path, String method, String status) {
        JsonNode operation = paths.get(path).get(method);
        assertThat(operation).as("no %s %s in the document", method, path).isNotNull();
        return mediaTypesOf(operation.get("responses").get(status).get("content"),
                status + " " + method + " " + path);
    }

    private List<String> requestMediaTypes(String path, String method) {
        JsonNode operation = paths.get(path).get(method);
        assertThat(operation).as("no %s %s in the document", method, path).isNotNull();
        return mediaTypesOf(operation.get("requestBody").get("content"), "body of " + method + " " + path);
    }

    @Test
    void bodiesAreDocumentedAsJsonRatherThanAsAnythingAtAll() {
        assertThat(responseMediaTypes("/api/sports", "get", "200"))
                .as("no controller declares produces, so without springdoc.default-produces-media-type "
                        + "the document says */* and a generated client mirrors that one for one")
                .containsExactly("application/json");
        assertThat(responseMediaTypes("/api/me/rank", "get", "200")).containsExactly("application/json");
        assertThat(requestMediaTypes("/api/groups", "post")).containsExactly("application/json");
    }

    @Test
    void theCatalogIsDocumentedAsPublicBecauseThatIsWhatItIs() {
        assertThat(demandsAToken("/api/sports", "get"))
                .as("a padlock here tells a client to send a token the server does not want")
                .isFalse();
        assertThat(demandsAToken("/api/competitions/{id}/standings", "get")).isFalse();
        assertThat(demandsAToken("/api/fixtures/{id}/lineups", "get")).isFalse();
        assertThat(demandsAToken("/api/auth/email/start", "post")).isFalse();
        assertThat(demandsAToken("/api/account-export/{token}", "get"))
                .as("the export link is opened from an email, usually in a browser; the link is the permission")
                .isFalse();
    }

    @Test
    void everyOperationSaysWhatSuccessLooksLike() {
        List<String> silent = new ArrayList<>();
        forEachOperation((name, operation) -> {
            List<String> codes = new ArrayList<>();
            operation.get("responses").fieldNames().forEachRemaining(codes::add);
            if (codes.stream().noneMatch(code -> code.startsWith("2"))) {
                silent.add(name + " " + codes);
            }
        });
        assertThat(silent)
                .as("declaring any @ApiResponse drops the response springdoc generated from the return "
                        + "type, so the success schema silently moves onto the error code and a generated "
                        + "client types the call as never")
                .isEmpty();
    }

    @Test
    void everyFailureIsTheProblemDetailWePromise() {
        List<String> wrong = new ArrayList<>();
        forEachOperation((name, operation) -> operation.get("responses").properties().forEach(response -> {
            if (response.getKey().startsWith("2")) {
                return;
            }
            JsonNode schema = response.getValue().path("content")
                    .path("application/problem+json").path("schema").path("$ref");
            if (!"#/components/schemas/ProblemDetail".equals(schema.asText())) {
                wrong.add(name + " " + response.getKey());
            }
        }));
        assertThat(wrong)
                .as("every handler returns a ProblemDetail, so an error carrying the success schema is the "
                        + "document lying about the one shape a client has to parse on every call")
                .isEmpty();
    }

    @Test
    void nestedSchemasKeepTheirOwnIdentity() {
        JsonNode schemas = document.get("components").get("schemas");
        assertThat(schemas.has("SeasonMarketSummary"))
                .as("springdoc keys schemas by simple class name, so an unnamed nested Summary is "
                        + "overwritten by whichever module registers one last")
                .isTrue();
        assertThat(schemas.get("SeasonMarketPick").get("properties").has("imageUrl")).isTrue();
    }

    @Test
    void creatingAndJoiningAGroupAnswerWithTheGroupRatherThanAnAnonymousMap() {
        assertThat(paths.get("/api/groups").get("post").get("responses").get("201").get("content")
                .get("application/json").get("schema").get("$ref").asText())
                .endsWith("/GroupDetail");
        assertThat(paths.get("/api/groups/join").get("post").get("responses").get("200").get("content")
                .get("application/json").get("schema").get("$ref").asText())
                .endsWith("/GroupJoinView");
        assertThat(paths.get("/api/groups/{groupId}/invite-code").get("post").get("responses").get("200")
                .get("content").get("application/json").get("schema").get("$ref").asText())
                .endsWith("/InviteCodeView");
    }

    @Test
    void everyResponseTheServerCanActuallySendIsInTheDocument() {
        JsonNode problem = document.get("components").get("schemas").get("ProblemDetail").get("properties");
        assertThat(problem.has("attemptsLeft"))
                .as("the code screen is built around this number and a generated client cannot see a member "
                        + "the schema never mentions")
                .isTrue();
        assertThat(problem.has("codeExpired")).isTrue();

        List<String> undeclared = new ArrayList<>();
        paths.properties().forEach(path -> {
            if (!path.getKey().startsWith("/api/auth/") && !path.getKey().startsWith("/api/me/account/email/")
                    || path.getKey().equals("/api/auth/refresh")) {
                return;
            }
            path.getValue().properties().forEach(operation -> {
                if (!operation.getValue().get("responses").has("429")) {
                    undeclared.add(operation.getKey().toUpperCase(Locale.ROOT) + " " + path.getKey());
                }
            });
        });
        assertThat(undeclared)
                .as("the rate-limit filter answers 429 on every one of these, and the list it reads is the "
                        + "same one the document reads")
                .isEmpty();

        assertThat(paths.get("/api/auth/refresh").get("post").get("responses").has("429"))
                .as("refresh is left out of the per-address limit, so the document must not promise a 429")
                .isFalse();

        assertThat(paths.get("/api/auth/social").get("post").get("responses").has("502"))
                .as("a provider outage is the one failure a client should retry rather than show as a bad "
                        + "token, and it is invisible unless the document says so")
                .isTrue();
    }

    @Test
    void nothingInTheApiRewritesWhatAHitIsWorth() {
        List<String> scoringOperations = new ArrayList<>();
        paths.properties().forEach(path -> {
            if (path.getKey().contains("scoring-rules")) {
                path.getValue().properties().forEach(operation ->
                        scoringOperations.add(operation.getKey().toUpperCase(Locale.ROOT) + " " + path.getKey()));
            }
        });
        assertThat(scoringOperations)
                .as("scoring is the same in every group and changes only with a migration, never through the API")
                .containsExactly("GET /api/scoring-rules");
    }

    @Test
    void everythingTouchingAPlayerStillAsksForOne() {
        assertThat(demandsAToken("/api/me/account", "get")).isTrue();
        assertThat(demandsAToken("/api/me/account/export", "post")).isTrue();
        assertThat(demandsAToken("/api/me/rank", "get")).isTrue();
        assertThat(demandsAToken("/api/leaderboard", "get")).isTrue();
        assertThat(demandsAToken("/api/groups", "post")).isTrue();
    }

    @Test
    void theDaysOfAListAreCountedInAZoneTheDocumentNames() {
        for (String path : List.of("/api/competitions/{competitionId}/fixtures", "/api/competitions/counts",
                "/api/me/fixtures/days")) {
            List<String> names = new ArrayList<>();
            paths.get(path).get("get").get("parameters").forEach(parameter -> names.add(parameter.get("name").asText()));
            assertThat(names)
                    .as("springdoc drops ZoneId parameters unless told otherwise, and a parameter missing from "
                            + "the document does not exist for a generated client")
                    .contains("zone");
        }
    }

    @Test
    void everyFieldOfAResponseIsRequiredBecauseJacksonAlwaysSendsIt() {
        JsonNode schemas = document.get("components").get("schemas");
        Set<String> sentByClients = schemasInRequestBodies(schemas);
        List<String> optional = new ArrayList<>();
        schemas.properties().forEach(schema -> {
            if (sentByClients.contains(schema.getKey()) || NOT_RECORDS.contains(schema.getKey())
                    || !schema.getValue().has("properties")) {
                return;
            }
            Set<String> required = new HashSet<>();
            schema.getValue().path("required").forEach(name -> required.add(name.asText()));
            schema.getValue().get("properties").fieldNames().forEachRemaining(property -> {
                if (!required.contains(property)) {
                    optional.add(schema.getKey() + "." + property);
                }
            });
        });
        assertThat(optional)
                .as("a response record's key is always in the body, null or not, so a generated client must "
                        + "not read it as possibly missing")
                .isEmpty();
    }

    @Test
    void aFieldDescribedAsSometimesNullIsNullableInTheDocument() {
        List<String> undeclared = new ArrayList<>();
        document.get("components").get("schemas").properties().forEach(schema -> schema.getValue()
                .path("properties").properties().forEach(property -> {
                    String description = property.getValue().path("description").asText("");
                    if (MENTIONS_NULL.matcher(description).find() && !NEVER_NULL.matcher(description).find()
                            && !nullable(property.getValue())) {
                        undeclared.add(schema.getKey() + "." + property.getKey());
                    }
                }));
        assertThat(undeclared)
                .as("the description promises a null the type does not allow: add @Nullable to the component")
                .isEmpty();
    }

    private static boolean nullable(JsonNode property) {
        JsonNode type = property.path("type");
        if (type.isArray()) {
            for (JsonNode name : type) {
                if ("null".equals(name.asText())) {
                    return true;
                }
            }
        }
        for (JsonNode part : property.path("anyOf")) {
            if ("null".equals(part.path("type").asText())) {
                return true;
            }
        }
        return false;
    }

    private Set<String> schemasInRequestBodies(JsonNode schemas) {
        Set<String> reached = new HashSet<>();
        forEachOperation((name, operation) -> operation.path("requestBody").path("content")
                .forEach(media -> collect(media.path("schema"), schemas, reached)));
        return reached;
    }

    private static void collect(JsonNode node, JsonNode schemas, Set<String> reached) {
        if (node.has("$ref")) {
            String name = node.get("$ref").asText().substring("#/components/schemas/".length());
            if (reached.add(name)) {
                collect(schemas.path(name), schemas, reached);
            }
            return;
        }
        node.forEach(child -> collect(child, schemas, reached));
    }
}
