package com.typer.groups.internal;

import com.typer.groups.internal.port.UserDirectoryPort;
import com.typer.notifications.NotificationsApi;
import com.typer.notifications.PushCategory;
import com.typer.notifications.PushMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupNotifierTest {

    private static final UUID GROUP = UUID.randomUUID();
    private static final UUID OWNER = UUID.randomUUID();
    private static final UUID NEWCOMER = UUID.randomUUID();

    @Mock
    UserDirectoryPort userDirectory;

    @Mock
    NotificationsApi notifications;

    @InjectMocks
    GroupNotifier notifier;

    @Test
    void theOwnerHearsWhoJoinedWhichGroupUnderTheGroupsSwitch() {
        when(userDirectory.profiles(List.of(NEWCOMER)))
                .thenReturn(Map.of(NEWCOMER, new UserDirectoryPort.PlayerProfile(NEWCOMER, "Ola", null)));

        notifier.onMemberJoined(new MemberJoined(GROUP, "Ekipa", OWNER, NEWCOMER));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PushMessage>> sent = ArgumentCaptor.forClass(List.class);
        verify(notifications).send(sent.capture());
        PushMessage message = sent.getValue().getFirst();
        assertThat(message.userId()).isEqualTo(OWNER);
        assertThat(message.category()).isEqualTo(PushCategory.GROUP_JOINED);
        assertThat(message.titleKey()).isEqualTo("push.group.joined.title");
        assertThat(message.bodyArgs()).containsExactly("Ola", "Ekipa");
        assertThat(message.data()).containsEntry("groupId", GROUP.toString());
    }
}
