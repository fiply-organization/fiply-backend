package com.typer.users.internal;

import com.typer.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@TestPropertySource(properties = "management.health.mail.enabled=false")
@Sql("/db/account-deletion-seed.sql")
class AccountExportIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("99e00000-0000-0000-0000-000000000001");
    private static final Pattern LINK = Pattern.compile("/api/account-export/([A-Za-z0-9_-]+)");

    @MockitoBean
    JavaMailSender mailSender;

    @Autowired
    AccountExportService accountExportService;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    WebApplicationContext context;

    @BeforeEach
    void signedIn() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(PLAYER.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        redis.delete(redis.keys("account:export:*"));
        reset(mailSender);
    }

    private SimpleMailMessage sentMail() {
        ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(mail.capture());
        return mail.getValue();
    }

    private String tokenFrom(SimpleMailMessage mail) {
        Matcher matcher = LINK.matcher(mail.getText());
        assertThat(matcher.find()).as("the mail has to carry the download link").isTrue();
        return matcher.group(1);
    }

    @Test
    void theLinkGoesToTheAddressOnTheAccountAndServesEveryModulesSection() {
        accountExportService.requestLink();

        SimpleMailMessage mail = sentMail();
        assertThat(mail.getTo()).containsExactly("leaving@example.com");
        AccountExport export = accountExportService.download(tokenFrom(mail));

        assertThat(export.account().id()).isEqualTo(PLAYER.toString());
        assertThat(export.account().email()).isEqualTo("leaving@example.com");
        assertThat(export.exportedAt()).isNotNull();
        assertThat(export.data())
                .as("users cannot reach into any of them, so every module holding something about the "
                        + "player hands its own slice in")
                .containsKeys("predictions", "groups", "friends", "achievements", "rank", "notifications");
        assertThat(export.data().get("predictions"))
                .as("an empty list is an answer; a missing key would look like a bug in the export")
                .isInstanceOf(List.class);
    }

    @Test
    void theLinkIsTheOnlyPermissionTheDownloadNeeds() throws Exception {
        accountExportService.requestLink();
        String token = tokenFrom(sentMail());
        SecurityContextHolder.clearContext();
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();

        mockMvc.perform(get("/api/account-export/" + token))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"account-export.json\""))
                .andExpect(jsonPath("$.account.id").value(PLAYER.toString()));
        mockMvc.perform(get("/api/account-export/" + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/account-export/not-a-token-we-issued"))
                .andExpect(status().isNotFound());
    }

    @Test
    void askingAgainWithinTheHourIsRefusedAndSendsNothing() {
        accountExportService.requestLink();
        clearInvocations(mailSender);

        assertThatThrownBy(accountExportService::requestLink)
                .isInstanceOfSatisfying(ExportRequestedTooSoonException.class,
                        e -> assertThat(e.retryAfter()).isPositive());
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void aMailThatNeverLeftDoesNotHoldThePlayerBackForAnHour() {
        doThrow(new MailSendException("SMTP down")).when(mailSender).send(any(SimpleMailMessage.class));

        assertThatThrownBy(accountExportService::requestLink).isInstanceOf(MailSendException.class);

        reset(mailSender);
        assertThatCode(accountExportService::requestLink)
                .as("the player saw an error and will try again; the first link never arrived")
                .doesNotThrowAnyException();
    }
}
