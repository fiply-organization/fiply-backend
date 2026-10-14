package com.fiply.friends.internal;

import com.fiply.friends.internal.port.UserDirectoryPort;
import com.fiply.notifications.NotificationsApi;
import com.fiply.notifications.PushCategory;
import com.fiply.notifications.PushMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
class FriendNotifier {

    private static final String INVITED_TITLE_KEY = "push.friend.invited.title";
    private static final String INVITED_BODY_KEY = "push.friend.invited.body";
    private static final String ACCEPTED_TITLE_KEY = "push.friend.accepted.title";
    private static final String ACCEPTED_BODY_KEY = "push.friend.accepted.body";

    private final UserDirectoryPort userDirectory;
    private final NotificationsApi notifications;

    @Async("pushExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onFriendshipNotice(FriendshipNotice notice) {
        UserDirectoryPort.PlayerProfile actor = userDirectory.profiles(List.of(notice.actorId())).get(notice.actorId());
        String login = actor == null || actor.login() == null ? "" : actor.login();
        boolean invited = notice.kind() == FriendshipNotice.Kind.INVITED;
        notifications.send(List.of(PushMessage.to(
                notice.recipientId(),
                PushCategory.FRIENDS,
                invited ? INVITED_TITLE_KEY : ACCEPTED_TITLE_KEY,
                invited ? INVITED_BODY_KEY : ACCEPTED_BODY_KEY,
                List.of(login),
                Map.of("type", invited ? "FRIEND_INVITED" : "FRIEND_ACCEPTED",
                        "userId", notice.actorId().toString()))));
    }
}
