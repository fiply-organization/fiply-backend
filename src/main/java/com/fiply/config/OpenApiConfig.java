package com.fiply.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.BooleanSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.method.HandlerMethod;

import java.time.ZoneId;
import java.util.Objects;

@Configuration
class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearer-jwt";
    private static final String PROBLEM_SCHEMA = "ProblemDetail";
    private static final String PROBLEM_REF = "#/components/schemas/" + PROBLEM_SCHEMA;
    private static final String PROBLEM_JSON = org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;

    static {
        SpringDocUtils.getConfig()
                .removeRequestWrapperToIgnore(ZoneId.class)
                .replaceWithSchema(ZoneId.class, new StringSchema().example("Europe/Warsaw"));
    }

    @Bean
    OpenAPI fiplyOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Fiply API")
                        .version("v0.0.1-SNAPSHOT")
                        .description("Football prediction game backend"))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT"))
                        .addSchemas(PROBLEM_SCHEMA, problemDetail()));
    }

    @Bean
    OperationCustomizer successStaysDeclaredAndFailuresAreProblemDetails() {
        return (operation, handlerMethod) -> {
            ApiResponses responses = operation.getResponses();
            if (responses == null || responses.isEmpty()) {
                return operation;
            }
            if (responses.keySet().stream().noneMatch(OpenApiConfig::isSuccess)) {
                declareSuccess(responses, successCode(handlerMethod));
            }
            responses.forEach((code, response) -> {
                if (!isSuccess(code)) {
                    response.setContent(problemContent());
                }
            });
            return operation;
        };
    }

    @Bean
    OpenApiCustomizer rateLimitedOperationsSayTheyCanRefuse(AuthRateLimitProperties limit) {
        return openApi -> openApi.getPaths().forEach((path, item) -> {
            if (RateLimitedPaths.covers(path)) {
                item.readOperations().forEach(operation -> operation.getResponses()
                        .addApiResponse(String.valueOf(HttpStatus.TOO_MANY_REQUESTS.value()), new ApiResponse()
                                .description(tooManyRequests(path, limit))
                                .content(problemContent())));
            }
        });
    }

    private static String tooManyRequests(String path, AuthRateLimitProperties limit) {
        String perAddress = "Too many requests: " + limit.requests() + " every " + limit.window().toSeconds()
                + " seconds from one address across every rate-limited path";
        if (path.startsWith("/api/petition-signatures")) {
            return perAddress + ". Retry-After carries the seconds to wait";
        }
        return perAddress + ", and separately a cap on how many sign-in codes one email address may ask for, "
                + "at most one a minute. Retry-After carries the seconds to wait";
    }

    private static void declareSuccess(ApiResponses responses, String code) {
        Content body = responses.values().stream()
                .map(ApiResponse::getContent)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
        responses.addApiResponse(code, new ApiResponse()
                .description(HttpStatus.valueOf(Integer.parseInt(code)).getReasonPhrase())
                .content(body));
    }

    private static String successCode(HandlerMethod handlerMethod) {
        ResponseStatus declared = AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getMethod(), ResponseStatus.class);
        if (declared == null) {
            declared = AnnotatedElementUtils.findMergedAnnotation(
                    handlerMethod.getBeanType(), ResponseStatus.class);
        }
        return String.valueOf(declared == null ? HttpStatus.OK.value() : declared.code().value());
    }

    private static boolean isSuccess(String code) {
        return code.startsWith("2");
    }

    private static Content problemContent() {
        return new Content().addMediaType(PROBLEM_JSON,
                new MediaType().schema(new Schema<>().$ref(PROBLEM_REF)));
    }

    private static Schema<?> problemDetail() {
        return new ObjectSchema()
                .description("RFC 9457 problem detail, the shape of every error this API returns. Extra "
                        + "members are allowed by the RFC and we use one: a failed validation adds errors.")
                .addProperty("type", new StringSchema()
                        .format("uri")
                        .description("Problem type, about:blank unless a specific one is defined"))
                .addProperty("title", new StringSchema().description("Short, human-readable summary"))
                .addProperty("status", new IntegerSchema()
                        .format("int32")
                        .description("Repeats the HTTP status code"))
                .addProperty("detail", new StringSchema()
                        .description("What went wrong on this request. Safe to log, never localised: it is "
                                + "written for developers, so a client showing errors to players maps the "
                                + "status to its own copy rather than printing this"))
                .addProperty("instance", new StringSchema()
                        .format("uri")
                        .description("The request path that failed"))
                .addProperty("errors", new ArraySchema()
                        .items(new StringSchema())
                        .description("Only on a 400 from request validation: one \"field: reason\" entry per "
                                + "violated constraint, sorted"))
                .addProperty("attemptsLeft", new IntegerSchema()
                        .format("int32")
                        .description("Only on a 401 from a sign-in or e-mail-change code: how many further "
                                + "tries this address has before the code is burned, 0 once it is. Counts down "
                                + "for every address, including ones we deliberately sent no code to, so the "
                                + "number never says whether an address exists"))
                .addProperty("codeExpired", new BooleanSchema()
                        .description("Only on a 401 from a sign-in or e-mail-change code: true when a code was "
                                + "issued for this address and its ten minutes ran out, false when the digits "
                                + "were simply wrong. The two ask the player for different things, one for a "
                                + "fresh code and one for a correction"))
                .addProperty("reason", new StringSchema()
                        .description("Only on a 409 that has more than one cause, so a client can tell them apart "
                                + "without reading detail: CURRENT_EMAIL_NOT_CONFIRMED and PROVIDER_OWNS_EMAIL "
                                + "on an email change, LOGIN_CHANGE_TOO_SOON on a nickname change, "
                                + "NICKNAME_CHOSEN and ACCOUNT_IN_USE on abandoning a sign-up, "
                                + "MEMBER_REMOVAL_LOCKED and COMPETITION_IN_PLAY on a group whose competitions "
                                + "are being played, GROUPS_TO_HAND_OVER on deleting an account, PREDICTION_LOCKED "
                                + "and CONCURRENT_UPDATE on saving a match prediction, MARKET_CLOSED and "
                                + "MARKET_NOT_OPEN on saving season picks, NICKNAME_REQUIRED on anything that would "
                                + "show the player to others (a bet, season picks, creating or joining a group, "
                                + "inviting or accepting a friend, opening a friend link) while the account still "
                                + "has the nickname generated at sign-up. Also on one 422: CONTRADICTORY_PICKS "
                                + "when season picks name one club for two markets that exclude each other (the pairs are listed "
                                + "on PUT /api/competitions/{competitionId}/season-predictions). And on any request "
                                + "carrying a token of a blocked account, POST /api/auth/refresh included: "
                                + "ACCOUNT_SUSPENDED with 403, ACCOUNT_DELETED with 401"))
                .addProperty("changeableFrom", new StringSchema()
                        .format("date-time")
                        .description("Only with LOGIN_CHANGE_TOO_SOON: when the nickname may be changed again"))
                .addProperty("groups", new ArraySchema()
                        .items(new ObjectSchema()
                                .addProperty("id", new StringSchema().format("uuid"))
                                .addProperty("name", new StringSchema()))
                        .description("Only with GROUPS_TO_HAND_OVER: the groups the player runs with other "
                                + "people in them, each to be handed over before the account can go"))
                .additionalProperties(Boolean.TRUE);
    }
}
