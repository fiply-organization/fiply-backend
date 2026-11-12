package com.fiply.groups.internal;

import com.fiply.groups.internal.port.UserDirectoryPort;
import com.fiply.notifications.NotificationsApi;
import com.fiply.notifications.PushCategory;
import com.fiply.notifications.PushMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.timeout;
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
        assertThat(message.titleKey()).isEqualTo("push_group_joined_title");
        assertThat(message.bodyArgs()).containsExactly("Ola", "Ekipa");
        assertThat(message.data()).containsEntry("groupId", GROUP.toString());
    }

    @Test
    void theInvitedPlayerHearsWhoInvitedThemToWhichGroupUnderTheGroupInvitesSwitch() {
        when(userDirectory.profiles(List.of(OWNER)))
                .thenReturn(Map.of(OWNER, new UserDirectoryPort.PlayerProfile(OWNER, "Karol", null)));

        notifier.onMemberInvited(new MemberInvited(GROUP, "Ekipa", NEWCOMER, OWNER));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PushMessage>> sent = ArgumentCaptor.forClass(List.class);
        verify(notifications).send(sent.capture());
        PushMessage message = sent.getValue().getFirst();
        assertThat(message.userId()).isEqualTo(NEWCOMER);
        assertThat(message.category()).isEqualTo(PushCategory.GROUP_INVITED);
        assertThat(message.titleKey()).isEqualTo("push_group_invited_title");
        assertThat(message.bodyKey()).isEqualTo("push_group_invited_body");
        assertThat(message.bodyArgs()).containsExactly("Karol", "Ekipa");
        assertThat(message.data()).containsEntry("type", "GROUP_INVITED")
                .containsEntry("groupId", GROUP.toString())
                .containsEntry("userId", OWNER.toString());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAsync
    @EnableTransactionManagement
    static class AsyncListeners {

        @Bean
        ThreadPoolTaskExecutor pushExecutor() {
            ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
            executor.setThreadNamePrefix("push-");
            return executor;
        }
    }

    @Test
    void thePushLeavesTheCommittingThreadForThePushExecutor() {
        AtomicReference<Thread> sender = new AtomicReference<>();
        doAnswer(invocation -> {
            sender.set(Thread.currentThread());
            return null;
        }).when(notifications).send(any());
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(UserDirectoryPort.class, () -> userDirectory);
            context.registerBean(NotificationsApi.class, () -> notifications);
            context.register(AsyncListeners.class, GroupNotifier.class);
            context.refresh();

            context.publishEvent(new MemberJoined(GROUP, "Ekipa", OWNER, NEWCOMER));

            verify(notifications, timeout(5_000)).send(any());
            assertThat(sender.get()).isNotNull().isNotSameAs(Thread.currentThread());
            assertThat(sender.get().getName()).startsWith("push-");
        }
    }
}
