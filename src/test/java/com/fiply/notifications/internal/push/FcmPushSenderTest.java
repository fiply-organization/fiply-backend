package com.fiply.notifications.internal.push;

import com.fiply.notifications.DevicePlatform;
import com.google.firebase.ErrorCode;
import com.google.firebase.FirebaseException;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.api.client.json.gson.GsonFactory;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.SendResponse;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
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

    @Test
    void everyDeliveryIsCountedByPlatformAndOutcome() throws Exception {
        FirebaseMessaging messaging = mock(FirebaseMessaging.class);
        SendResponse sent = mock(SendResponse.class);
        when(sent.isSuccessful()).thenReturn(true);
        SendResponse gone = mock(SendResponse.class);
        FirebaseMessagingException unregistered = failure(ErrorCode.NOT_FOUND, MessagingErrorCode.UNREGISTERED);
        when(gone.getException()).thenReturn(unregistered);
        BatchResponse response = mock(BatchResponse.class);
        when(response.getResponses()).thenReturn(List.of(sent, gone));
        when(messaging.sendEach(anyList())).thenReturn(response);
        SimpleMeterRegistry meters = new SimpleMeterRegistry();

        List<String> forgotten = new FcmPushSender(messaging, meters).send(List.of(
                delivery("alive", DevicePlatform.IOS), delivery("uninstalled", DevicePlatform.ANDROID)));

        assertThat(forgotten).containsExactly("uninstalled");
        assertThat(meters.get("push.deliveries").tags("platform", "ios", "outcome", "sent").counter().count())
                .as("a successful send is otherwise invisible: nothing is logged for it")
                .isEqualTo(1);
        assertThat(meters.get("push.deliveries").tags("platform", "android", "outcome", "unregistered").counter().count())
                .isEqualTo(1);
    }

    @Test
    void titleArgumentsReachBothMobilePlatforms() throws Exception {
        FirebaseMessaging messaging = mock(FirebaseMessaging.class);
        BatchResponse response = mock(BatchResponse.class);
        when(response.getResponses()).thenReturn(List.of());
        when(messaging.sendEach(anyList())).thenReturn(response);
        List<PushSender.Delivery> deliveries = List.of(DevicePlatform.ANDROID, DevicePlatform.IOS).stream()
                .map(platform -> new PushSender.Delivery("token", platform, "push_v2_goal_title",
                        List.of("Legia", "1", "0", "Lech"), "push_v2_goal_body", List.of("45", "Kowalski"), Map.of()))
                .toList();

        new FcmPushSender(messaging, new SimpleMeterRegistry()).send(deliveries);

        ArgumentCaptor<List<Message>> captor = ArgumentCaptor.captor();
        verify(messaging).sendEach(captor.capture());
        String android = GsonFactory.getDefaultInstance().toString(captor.getValue().get(0));
        String ios = GsonFactory.getDefaultInstance().toString(captor.getValue().get(1));
        assertThat(android).contains("\"title_loc_args\":[\"Legia\",\"1\",\"0\",\"Lech\"]")
                .contains("\"body_loc_args\":[\"45\",\"Kowalski\"]");
        assertThat(ios).contains("\"title-loc-args\":[\"Legia\",\"1\",\"0\",\"Lech\"]")
                .contains("\"loc-args\":[\"45\",\"Kowalski\"]");
    }

    private static PushSender.Delivery delivery(String token, DevicePlatform platform) {
        return new PushSender.Delivery(token, platform, "push_title", List.of(), "push_body", List.of(), Map.of());
    }

    private static FirebaseMessagingException failure(ErrorCode code, MessagingErrorCode messagingCode) {
        FirebaseMessagingException failure = mock(FirebaseMessagingException.class);
        when(failure.getErrorCode()).thenReturn(code);
        when(failure.getMessagingErrorCode()).thenReturn(messagingCode);
        return failure;
    }
}
