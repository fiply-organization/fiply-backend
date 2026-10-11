package com.fiply.friends.internal;

import com.fiply.friends.internal.port.UserDirectoryPort;
import com.fiply.notifications.NotificationsApi;
import com.fiply.notifications.PushCategory;
import com.fiply.notifications.PushMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FriendNotifierTest {

    private static final UUID ALA = UUID.randomUUID();
    private static final UUID BARTEK = UUID.randomUUID();

    @Mock
    UserDirectoryPort userDirectory;

    @Mock
    NotificationsApi notifications;

    @SuppressWarnings("unchecked")
    private PushMessage sent() {
        ArgumentCaptor<Collection<PushMessage>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(notifications).send(captor.capture());
        return captor.getValue().iterator().next();
    }

    @Test
    void anInvitationTellsTheInviteeWhoAsked() {
        when(userDirectory.profiles(List.of(ALA)))
                .thenReturn(Map.of(ALA, new UserDirectoryPort.PlayerProfile(ALA, "ala", null)));

        new FriendNotifier(userDirectory, notifications)
                .onFriendshipNotice(new FriendshipNotice(BARTEK, ALA, FriendshipNotice.Kind.INVITED));

        PushMessage message = sent();
        assertThat(message.userId()).isEqualTo(BARTEK);
        assertThat(message.category()).isEqualTo(PushCategory.FRIENDS);
        assertThat(message.titleKey()).isEqualTo("push.friend.invited.title");
        assertThat(message.bodyArgs()).containsExactly("ala");
        assertThat(message.data()).containsEntry("type", "FRIEND_INVITED").containsEntry("userId", ALA.toString());
    }

    @Test
    void anAcceptanceTellsTheOneWhoInvited() {
        when(userDirectory.profiles(List.of(BARTEK)))
                .thenReturn(Map.of(BARTEK, new UserDirectoryPort.PlayerProfile(BARTEK, "bartek", null)));

        new FriendNotifier(userDirectory, notifications)
                .onFriendshipNotice(new FriendshipNotice(ALA, BARTEK, FriendshipNotice.Kind.ACCEPTED));

        PushMessage message = sent();
        assertThat(message.userId()).isEqualTo(ALA);
        assertThat(message.titleKey()).isEqualTo("push.friend.accepted.title");
        assertThat(message.data()).containsEntry("type", "FRIEND_ACCEPTED");
    }
}
