package com.fiply.notifications.internal.push;

import com.google.firebase.ErrorCode;
import com.google.firebase.FirebaseException;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FcmPushSenderTest {

    @Test
    void aDeviceTheProviderNoLongerKnowsIsForgotten() {
        assertThat(FcmPushSender.forgetToken(failure(ErrorCode.NOT_FOUND, MessagingErrorCode.UNREGISTERED), true))
                .as("the app was uninstalled, so this token would cost us a request on every match forever")
                .isTrue();
        assertThat(FcmPushSender.forgetToken(failure(ErrorCode.INVALID_ARGUMENT, MessagingErrorCode.INVALID_ARGUMENT), true))
                .as("FCM returns this for a malformed payload too, so one bad send would unregister "
                        + "every device in the batch")
                .isFalse();
    }

    @Test
    void aProviderOutageNeverWipesDevices() {
        assertThat(FcmPushSender.forgetToken(failure(ErrorCode.UNAVAILABLE, MessagingErrorCode.UNAVAILABLE), true)).isFalse();
        assertThat(FcmPushSender.forgetToken(failure(ErrorCode.INTERNAL, MessagingErrorCode.INTERNAL), true)).isFalse();
        assertThat(FcmPushSender.forgetToken(failure(ErrorCode.RESOURCE_EXHAUSTED, MessagingErrorCode.QUOTA_EXCEEDED), true)).isFalse();
    }

    @Test
    void aRejectionIsLoggedWithItsCodeSoAPermissionProblemIsVisible() {
        FirebaseException rejected = new FirebaseException(ErrorCode.PERMISSION_DENIED,
                "Unexpected HTTP response with status: 403", new java.util.zip.ZipException("Not in GZIP format"));

        assertThat(FcmPushSender.describe(rejected))
                .as("the bare message said only 403, which hid a missing IAM role on the service account")
                .contains("PERMISSION_DENIED")
                .contains("ZipException");
    }

    @Test
    void aFailureWithoutAnErrorCodeKeepsTheDevice() {
        assertThat(FcmPushSender.forgetToken(null, true))
                .as("we only delete on a code that certainly means the device is gone")
                .isFalse();
        assertThat(FcmPushSender.forgetToken(failure(ErrorCode.UNKNOWN, null), true)).isFalse();
    }

    @Test
    void aNotFoundWhoseBodyCouldNotBeReadStillForgetsTheDevice() {
        assertThat(FcmPushSender.forgetToken(failure(ErrorCode.NOT_FOUND, null), true))
                .as("FCM answers a dead token with 404; when the gzip body is unreadable the messaging code "
                        + "is lost, and the token would otherwise fail on every match forever")
                .isTrue();
    }

    @Test
    void aNotFoundAcrossAWholeBatchIsAWrongProjectNotDeadDevices() {
        assertThat(FcmPushSender.forgetToken(failure(ErrorCode.NOT_FOUND, null), false))
                .as("a wrong Firebase project answers 404 to every message, which must not wipe every device")
                .isFalse();
        assertThat(FcmPushSender.forgetToken(failure(ErrorCode.NOT_FOUND, MessagingErrorCode.UNREGISTERED), false))
                .as("an explicit UNREGISTERED is trusted on its own")
                .isTrue();
    }

    private static FirebaseMessagingException failure(ErrorCode code, MessagingErrorCode messagingCode) {
        FirebaseMessagingException failure = mock(FirebaseMessagingException.class);
        when(failure.getErrorCode()).thenReturn(code);
        when(failure.getMessagingErrorCode()).thenReturn(messagingCode);
        return failure;
    }
}
