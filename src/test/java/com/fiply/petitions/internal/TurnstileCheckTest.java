package com.fiply.petitions.internal;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TurnstileCheckTest {

    private static TurnstileCheck withSecret(String secret) {
        return new TurnstileCheck(new PetitionProperties(Duration.ofDays(7), Duration.ofMinutes(10), secret, 500, 3000));
    }

    @Test
    void withoutASecretTheCheckIsOffSoTheSiteCanShipTheWidgetFirst() {
        assertThatCode(() -> withSecret("").requirePassed(null)).doesNotThrowAnyException();
        assertThatCode(() -> withSecret(null).requirePassed(null)).doesNotThrowAnyException();
    }

    @Test
    void withASecretASignatureWithoutATokenIsRefusedBeforeAskingCloudflare() {
        assertThatThrownBy(() -> withSecret("secret").requirePassed(null))
                .isInstanceOf(CaptchaRejectedException.class);
        assertThatThrownBy(() -> withSecret("secret").requirePassed("  "))
                .isInstanceOf(CaptchaRejectedException.class);
    }
}
