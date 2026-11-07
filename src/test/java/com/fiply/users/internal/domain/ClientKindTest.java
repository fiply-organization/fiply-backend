package com.fiply.users.internal.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ClientKindTest {

    @Test
    void theAppAndTheBrowserAreToldApartByWhatTheirHttpStackSends() {
        assertThat(ClientKind.fromUserAgent("okhttp/4.12.0")).isEqualTo(ClientKind.ANDROID);
        assertThat(ClientKind.fromUserAgent("Fiply/42 CFNetwork/1498.700.2 Darwin/23.6.0")).isEqualTo(ClientKind.IOS);
        assertThat(ClientKind.fromUserAgent("Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15"))
                .as("Safari on an iPhone is the website, not the app")
                .isEqualTo(ClientKind.WEB);
        assertThat(ClientKind.fromUserAgent("PostmanRuntime/7.39.0")).isEqualTo(ClientKind.OTHER);
        assertThat(ClientKind.fromUserAgent(null)).isEqualTo(ClientKind.OTHER);
    }
}
