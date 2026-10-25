package com.fiply.groups.internal;

import com.fiply.groups.internal.port.UserDirectoryPort;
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
class GroupNotifier {

    private static final String JOINED_TITLE_KEY = "push_group_joined_title";
    private static final String JOINED_BODY_KEY = "push_group_joined_body";

    private final UserDirectoryPort userDirectory;
    private final NotificationsApi notifications;

    @Async("pushExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onMemberJoined(MemberJoined event) {
        UserDirectoryPort.PlayerProfile member = userDirectory.profiles(List.of(event.memberId()))
                .get(event.memberId());
        String login = member == null || member.login() == null ? "" : member.login();
        notifications.send(List.of(PushMessage.to(
                event.ownerId(),
                PushCategory.GROUP_JOINED,
                JOINED_TITLE_KEY,
                JOINED_BODY_KEY,
                List.of(login, event.groupName()),
                Map.of("type", "GROUP_JOINED",
                        "groupId", event.groupId().toString(),
                        "userId", event.memberId().toString()))));
    }
}
