package com.fiply.petitions.internal;

import com.fiply.shared.LogMasking;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;

@Slf4j
@Component
class TurnstileCheck {

    private static final String SITEVERIFY = "https://challenges.cloudflare.com/turnstile/v0/siteverify";
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final PetitionProperties properties;
    private final RestClient client;

    TurnstileCheck(PetitionProperties properties) {
        this.properties = properties;
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(TIMEOUT).build());
        requestFactory.setReadTimeout(TIMEOUT);
        this.client = RestClient.builder().requestFactory(requestFactory).build();
    }

    void requirePassed(String token) {
        String secret = properties.turnstileSecret();
        if (secret == null || secret.isBlank()) {
            return;
        }
        if (token == null || token.isBlank()) {
            throw new CaptchaRejectedException();
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("secret", secret);
        form.add("response", token);
        Verdict verdict;
        try {
            verdict = client.post().uri(SITEVERIFY)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(Verdict.class);
        } catch (RestClientException e) {
            log.warn("Turnstile could not be reached, letting the signature through (fail-open): {}",
                    LogMasking.describe(e));
            return;
        }
        if (verdict == null || !verdict.success()) {
            throw new CaptchaRejectedException();
        }
    }

    record Verdict(boolean success) {
    }
}
