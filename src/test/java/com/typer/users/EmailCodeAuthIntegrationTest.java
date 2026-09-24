package com.typer.users;

import com.typer.IntegrationTest;
import com.typer.users.internal.identity.Provider;
import com.typer.users.internal.identity.VerifiedIdentity;
import com.typer.users.internal.identity.social.SocialVerifiers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@TestPropertySource(properties = "management.health.mail.enabled=false")
class EmailCodeAuthIntegrationTest {

    private static final Pattern CODE = Pattern.compile("\\b(\\d{6})\\b");
    private static final Pattern ACCESS_TOKEN = Pattern.compile("\"accessToken\":\"([^\"]+)\"");
    private static final String EMAIL = "e2e-code@example.com";

    @Autowired
    WebApplicationContext context;

    @MockitoBean
    JavaMailSender mailSender;

    @MockitoBean
    SocialVerifiers socialVerifiers;

    @Autowired
    JdbcTemplate jdbcTemplate;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void emailCodeFlow_provisionsUserAndIssuesUsableAccessToken() throws Exception {
        mockMvc.perform(post("/api/auth/email/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + EMAIL + "\"}"))
                .andExpect(status().isOk());

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        String code = extract(CODE, captor.getValue().getText());

        String verifyBody = mockMvc.perform(post("/api/auth/email/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + EMAIL + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String accessToken = extract(ACCESS_TOKEN, verifyBody);

        mockMvc.perform(get("/api/me/groups")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/me/groups"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anAddressTypedWithCapitalsSignsIntoTheSameAccount() throws Exception {
        String local = "case." + UUID.randomUUID().toString().substring(0, 8);

        signInWithCode(" " + local.toUpperCase() + "@Gmail.com ", local + "@gmail.com")
                .andExpect(jsonPath("$.newUser").value(true));
        signInWithCode(local + "@GMAIL.COM", "Case" + local.substring(4) + "@gmail.com")
                .andExpect(jsonPath("$.newUser").value(false));

        assertThat(jdbcTemplate.queryForList(
                "select email from users where lower(email) = ?", String.class, local + "@gmail.com"))
                .as("one account, stored the way it is compared")
                .containsExactly(local + "@gmail.com");
    }

    @Test
    void googleWithACapitalisedAddressLinksToTheAccountMadeWithACode() throws Exception {
        String address = "linked." + UUID.randomUUID().toString().substring(0, 8) + "@gmail.com";
        signInWithCode(address, address).andExpect(jsonPath("$.newUser").value(true));
        when(socialVerifiers.verify(eq(Provider.GOOGLE), anyString()))
                .thenReturn(new VerifiedIdentity(Provider.GOOGLE, "google-" + address, address.toUpperCase(), true));

        mockMvc.perform(post("/api/auth/social")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"GOOGLE\",\"idToken\":\"token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newUser").value(false));

        assertThat(jdbcTemplate.queryForObject(
                "select count(distinct user_id) from user_identities where lower(email) = ?", Integer.class, address))
                .as("both sign-in methods lead to one player")
                .isEqualTo(1);
    }

    @Test
    void capitalisedVariantsOfOneAddressShareOneSendingLimit() throws Exception {
        String local = "budget." + UUID.randomUUID().toString().substring(0, 8);
        List<String> variants = List.of(local + "@example.com", local.toUpperCase() + "@example.com",
                local + "@EXAMPLE.COM", " " + local + "@Example.com", "Budget" + local.substring(6) + "@example.com");
        for (String variant : variants) {
            startCode(variant).andExpect(status().isOk());
        }

        startCode(local.toUpperCase() + "@EXAMPLE.COM").andExpect(status().isTooManyRequests());
    }

    @Test
    void aMailProviderOutageIsA503TheClientCanRetryNotAnUnexplained500() throws Exception {
        doThrow(new MailSendException("connection refused")).when(mailSender).send(any(SimpleMailMessage.class));

        startCode("outage." + UUID.randomUUID().toString().substring(0, 8) + "@example.com")
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    private ResultActions startCode(String email) throws Exception {
        return mockMvc.perform(post("/api/auth/email/start")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\"}"));
    }

    private ResultActions signInWithCode(String startWith, String verifyWith) throws Exception {
        startCode(startWith).andExpect(status().isOk());
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, atLeastOnce()).send(captor.capture());
        String code = extract(CODE, captor.getValue().getText());
        return mockMvc.perform(post("/api/auth/email/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + verifyWith + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk());
    }

    private static String extract(Pattern pattern, String source) {
        Matcher matcher = pattern.matcher(source);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
}
