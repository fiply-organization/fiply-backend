package com.fiply.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

@Slf4j
@Component
@RequiredArgsConstructor
@Profile("prod")
class ProductionConfigurationCheck implements InitializingBean {

    private static final Set<String> MOCK_LEAGUE_IDS = Set.of("1001", "1002");
    private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1", "mailpit", "football-mock");

    private final Environment environment;

    @Override
    public void afterPropertiesSet() {
        List<String> problems = problems();
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Refusing to start with the prod profile: " + String.join("; ", problems));
        }
        if (mockFootballAllowed()) {
            log.warn("FOOTBALL_ALLOW_MOCK is on: football data comes from the API-Football mock, not the real provider");
        }
    }

    List<String> problems() {
        List<String> problems = new ArrayList<>();
        if (blank("app.auth.rsa-private-key")) {
            problems.add("AUTH_RSA_PRIVATE_KEY is empty, so access tokens would be signed with a key that dies on restart");
        }
        if (value("app.auth.issuer").contains(".local")) {
            problems.add("AUTH_ISSUER still points at a .local address");
        }
        if (LOCAL_HOSTS.contains(value("spring.mail.host").toLowerCase(Locale.ROOT))) {
            problems.add("MAIL_HOST points at a development mail catcher, so sign-in codes would never arrive");
        }
        if (!enabled("spring.mail.properties.mail.smtp.starttls.enable", false)) {
            problems.add("MAIL_SMTP_STARTTLS must be true, or sign-in codes would cross the network in the clear");
        }
        if (value("app.auth.mail-from").isEmpty() || value("app.auth.mail-from").contains(".local")) {
            problems.add("AUTH_MAIL_FROM is still the development sender, which the mail provider rejects");
        }
        if (corsOrigins().anyMatch(origin -> !origin.startsWith("https://") || LOCAL_HOSTS.contains(host(origin)))) {
            problems.add("CORS_ALLOWED_ORIGINS must list only public https origins");
        }
        if (blank("apifootball.key")) {
            problems.add("API_FOOTBALL_KEY is empty");
        }
        if (blank("fcm.credentials-path") && blank("fcm.credentials-base64")) {
            problems.add("FCM_CREDENTIALS_PATH and FCM_CREDENTIALS_B64 are both empty, so no push would ever leave");
        }
        if (!mockFootballAllowed()) {
            footballSourceProblems(problems);
        }
        if (blank("app.oauth.google.client-ids") && blank("app.oauth.apple.client-ids")) {
            problems.add("GOOGLE_CLIENT_IDS and APPLE_CLIENT_IDS are both empty, so social sign-in would reject everybody");
        }
        if (enabled("springdoc.api-docs.enabled", true) || enabled("springdoc.swagger-ui.enabled", true)) {
            problems.add("SPRINGDOC_API_DOCS_ENABLED and SPRINGDOC_SWAGGER_UI_ENABLED must be false");
        }
        if (!enabled("app.auth.cookie.secure", false)) {
            problems.add("AUTH_COOKIE_SECURE must be true");
        }
        String publicUrl = value("app.account.export.link-base");
        if (!publicUrl.startsWith("https://") || LOCAL_HOSTS.contains(host(publicUrl))) {
            problems.add("PUBLIC_URL must be the public https address, or the data export email carries a dead link");
        }
        return problems;
    }

    private boolean mockFootballAllowed() {
        return enabled("app.football.allow-mock", false);
    }

    private void footballSourceProblems(List<String> problems) {
        if (LOCAL_HOSTS.contains(host(value("apifootball.base-url")))) {
            problems.add("API_FOOTBALL_BASE_URL points at the local mock");
        }
        if (leagueIds().stream().anyMatch(MOCK_LEAGUE_IDS::contains)) {
            problems.add("FOOTBALL_SYNC_LEAGUES contains the mock's leagues 1001 and 1002");
        }
    }

    private String value(String property) {
        return environment.getProperty(property, "").strip();
    }

    private boolean blank(String property) {
        return value(property).isEmpty();
    }

    private boolean enabled(String property, boolean whenMissing) {
        return environment.getProperty(property, Boolean.class, whenMissing);
    }

    private Stream<String> corsOrigins() {
        return Arrays.stream(value("app.cors.allowed-origins").split(","))
                .map(String::strip)
                .filter(origin -> !origin.isEmpty());
    }

    private List<String> leagueIds() {
        return Arrays.stream(value("football.sync.league-api-ids").split(","))
                .map(String::strip)
                .toList();
    }

    private static String host(String url) {
        try {
            String host = URI.create(url).getHost();
            return host == null ? "" : host.toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException e) {
            return "";
        }
    }
}
