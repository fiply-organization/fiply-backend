package com.typer.users;

import com.typer.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import com.typer.users.internal.mail.BrandedMail;
import com.typer.users.internal.mail.MailOutbox;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"football.sync.enabled=false", "spring.cache.type=none",
        "management.health.mail.enabled=false", "app.auth.code-sends.spacing=60s"})
@Import(TestcontainersConfiguration.class)
class CodeSpacingIntegrationTest {

    @Autowired
    WebApplicationContext context;

    @MockitoBean
    MailOutbox mailSender;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void aSecondCodeToTheSameAddressWaitsAMinuteAndSaysHowLong() throws Exception {
        String address = "spacing." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        start(address).andExpect(status().isOk());

        String retryAfter = start(address.toUpperCase())
                .andExpect(status().isTooManyRequests())
                .andReturn().getResponse().getHeader(HttpHeaders.RETRY_AFTER);

        assertThat(Integer.parseInt(retryAfter)).isBetween(1, 60);
        start("other." + address).andExpect(status().isOk());
    }

    private ResultActions start(String email) throws Exception {
        return mockMvc.perform(post("/api/auth/email/start")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\"}"));
    }
}
