package com.fiply.shared;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LogMaskingTest {

    @Test
    void hidesTheLocalPartOfAnEmailAndKeepsTheDomain() {
        assertThat(LogMasking.apply("Key (email)=(jan.kowalski@example.com) already exists"))
                .as("a unique violation quotes the offending value straight into the message")
                .isEqualTo("Key (email)=(<email>@example.com) already exists");
    }

    @Test
    void hidesAccessTokens() {
        String jwt = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ1c2VyIn0.c2lnbmF0dXJlLXZhbHVl";

        assertThat(LogMasking.apply("token=" + jwt)).isEqualTo("token=<jwt>");
        assertThat(LogMasking.apply("Authorization: Bearer " + jwt))
                .as("the shape is recognised before the header is, and either way nothing readable survives")
                .isEqualTo("Authorization: Bearer <jwt>");
    }

    @Test
    void hidesBearerHeadersEvenWhenTheTokenIsNotAJwt() {
        assertThat(LogMasking.apply("Authorization: Bearer 7f3a91cc-opaque-refresh"))
                .isEqualTo("Authorization: Bearer <token>");
    }

    @Test
    void hidesLongOpaqueSecretsLikeHashesAndDeviceTokens() {
        assertThat(LogMasking.apply("hash=9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08"))
                .isEqualTo("hash=<secret>");
    }

    @Test
    void keepsTheIdentifiersWeActuallyDebugWith() {
        String line = "Cleared group membership of deleted user 99e00000-0000-0000-0000-000000000001, fixture 950001";

        assertThat(LogMasking.apply(line))
                .as("a masker that eats user ids and fixture ids makes the logs useless")
                .isEqualTo(line);
    }

    @Test
    void masksTheWholeStackTraceIncludingNestedCauses() {
        Exception cause = new IllegalStateException("duplicate key value violates unique constraint: jan@example.com");
        Exception wrapper = new RuntimeException("could not execute statement", cause);

        String described = LogMasking.describe(wrapper);

        assertThat(described).contains("<email>@example.com");
        assertThat(described).doesNotContain("jan@example.com");
        assertThat(described).contains("could not execute statement");
    }

    @Test
    void leavesTheStackFramesReadable() {
        String frame = "	at org.springframework.beans.factory.support."
                + "AbstractAutowireCapableBeanFactory.doCreateBean(AbstractAutowireCapableBeanFactory.java:657)";

        assertThat(LogMasking.apply(frame))
                .as("a masker that eats class names longer than thirty-two characters hides the whole trace")
                .isEqualTo(frame);
    }

    @Test
    void survivesNothingToMask() {
        assertThat(LogMasking.apply(null)).isNull();
        assertThat(LogMasking.apply("")).isEmpty();
        assertThat(LogMasking.apply("plain message")).isEqualTo("plain message");
    }
}
