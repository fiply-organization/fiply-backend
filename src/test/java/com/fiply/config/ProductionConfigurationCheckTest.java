package com.fiply.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.annotation.Profile;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductionConfigurationCheckTest {

    private static MockEnvironment readyForProduction() {
        return new MockEnvironment()
                .withProperty("app.auth.rsa-private-key", "-----BEGIN PRIVATE KEY-----")
                .withProperty("app.auth.issuer", "https://fiply.app")
                .withProperty("spring.mail.host", "email-smtp.eu-central-1.amazonaws.com")
                .withProperty("spring.mail.properties.mail.smtp.starttls.enable", "true")
                .withProperty("app.auth.mail-from", "noreply@fiply.app")
                .withProperty("app.cors.allowed-origins", "https://fiply.app")
                .withProperty("apifootball.key", "live-key")
                .withProperty("apifootball.base-url", "https://v3.football.api-sports.io")
                .withProperty("football.sync.league-api-ids", "39, 106")
                .withProperty("app.oauth.google.client-ids", "web-client")
                .withProperty("app.oauth.apple.client-ids", "")
                .withProperty("springdoc.api-docs.enabled", "false")
                .withProperty("springdoc.swagger-ui.enabled", "false")
                .withProperty("app.auth.cookie.secure", "true")
                .withProperty("app.account.export.link-base", "https://fiply.app")
                .withProperty("fcm.credentials-base64", "e30=");
    }

    @Test
    void aCompleteProductionSetupStarts() {
        assertThatCode(() -> new ProductionConfigurationCheck(readyForProduction()).afterPropertiesSet())
                .doesNotThrowAnyException();
    }

    @ParameterizedTest(name = "{0}={1}")
    @CsvSource(delimiter = '|', value = {
            "app.auth.rsa-private-key|''|AUTH_RSA_PRIVATE_KEY",
            "app.auth.issuer|https://api.fiply.local|AUTH_ISSUER",
            "spring.mail.host|mailpit|MAIL_HOST",
            "spring.mail.host|localhost|MAIL_HOST",
            "spring.mail.properties.mail.smtp.starttls.enable|false|MAIL_SMTP_STARTTLS",
            "app.auth.mail-from|noreply@fiply.local|AUTH_MAIL_FROM",
            "app.cors.allowed-origins|http://localhost:3000|CORS_ALLOWED_ORIGINS",
            "app.cors.allowed-origins|'https://fiply.app, http://fiply.app'|CORS_ALLOWED_ORIGINS",
            "apifootball.key|'  '|API_FOOTBALL_KEY",
            "apifootball.base-url|http://football-mock:8080|API_FOOTBALL_BASE_URL",
            "football.sync.league-api-ids|39,1001|FOOTBALL_SYNC_LEAGUES",
            "app.oauth.google.client-ids|''|GOOGLE_CLIENT_IDS",
            "fcm.credentials-base64|''|FCM_CREDENTIALS_B64",
            "springdoc.api-docs.enabled|true|SPRINGDOC_API_DOCS_ENABLED",
            "springdoc.swagger-ui.enabled|true|SPRINGDOC_SWAGGER_UI_ENABLED",
            "app.auth.cookie.secure|false|AUTH_COOKIE_SECURE",
            "app.account.export.link-base|http://localhost:8080|PUBLIC_URL",
            "app.account.export.link-base|http://fiply.app|PUBLIC_URL"
    })
    void aDevelopmentLeftoverStopsTheStartAndNamesTheVariable(String property, String value, String variable) {
        MockEnvironment environment = readyForProduction().withProperty(property, value);

        assertThatThrownBy(() -> new ProductionConfigurationCheck(environment).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(variable);
    }

    @Test
    void everyProblemIsReportedAtOnceSoOneStartShowsTheWholeList() {
        MockEnvironment environment = readyForProduction()
                .withProperty("app.auth.rsa-private-key", "")
                .withProperty("spring.mail.host", "mailpit")
                .withProperty("apifootball.key", "");

        assertThat(new ProductionConfigurationCheck(environment).problems()).hasSize(3);
    }

    @Test
    void anExplicitMockSwitchLetsTheMockFeedFootballDataWhileEveryOtherCheckStays() {
        MockEnvironment environment = readyForProduction()
                .withProperty("app.football.allow-mock", "true")
                .withProperty("apifootball.base-url", "http://football-mock:8080")
                .withProperty("football.sync.league-api-ids", "1001,1002");

        assertThat(new ProductionConfigurationCheck(environment).problems()).isEmpty();

        environment.withProperty("apifootball.key", "").withProperty("app.auth.cookie.secure", "false");

        assertThat(new ProductionConfigurationCheck(environment).problems())
                .hasSize(2)
                .anySatisfy(problem -> assertThat(problem).contains("API_FOOTBALL_KEY"))
                .anySatisfy(problem -> assertThat(problem).contains("AUTH_COOKIE_SECURE"));
    }

    @Test
    void theCheckOnlyExistsUnderTheProdProfile() {
        assertThat(ProductionConfigurationCheck.class.getAnnotation(Profile.class).value()).containsExactly("prod");
    }
}
