package com.typer.notifications.internal.push;

import com.google.firebase.messaging.MessagingErrorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FcmPushSenderTest {

    @Test
    void aDeviceTheProviderNoLongerKnowsIsForgotten() {
        assertThat(FcmPushSender.forgetToken(MessagingErrorCode.UNREGISTERED))
                .as("the app was uninstalled, so this token would cost us a request on every match forever")
                .isTrue();
        assertThat(FcmPushSender.forgetToken(MessagingErrorCode.INVALID_ARGUMENT))
                .as("FCM returns this for a malformed payload too, so one bad send would unregister "
                        + "every device in the batch")
                .isFalse();
    }

    @Test
    void aProviderOutageNeverWipesDevices() {
        assertThat(FcmPushSender.forgetToken(MessagingErrorCode.UNAVAILABLE)).isFalse();
        assertThat(FcmPushSender.forgetToken(MessagingErrorCode.INTERNAL)).isFalse();
        assertThat(FcmPushSender.forgetToken(MessagingErrorCode.QUOTA_EXCEEDED)).isFalse();
    }

    @Test
    void aFailureWithoutAnErrorCodeKeepsTheDevice() {
        assertThat(FcmPushSender.forgetToken(null))
                .as("we only delete on a code that certainly means the device is gone")
                .isFalse();
    }
}
