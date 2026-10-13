package com.fiply.users.internal;

import com.fiply.shared.PlayerActivity;
import com.fiply.shared.events.UserDeletedEvent;
import com.fiply.users.internal.domain.EmailLoginCodeRepository;
import com.fiply.users.internal.domain.RefreshTokenRepository;
import com.fiply.users.internal.domain.Language;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserIdentityRepository;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.port.CurrentUserPort;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AbandonedSignUpRemovalTest {

    private static final Instant NOW = Instant.parse("2026-10-11T03:10:00Z");
    private static final OffsetDateTime CUTOFF = OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).minusDays(30);

    private final UserRepository users = mock(UserRepository.class);
    private final UserIdentityRepository identities = mock(UserIdentityRepository.class);
    private final RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);
    private final EmailLoginCodeRepository codes = mock(EmailLoginCodeRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final Set<UUID> active = new HashSet<>();
    private final PlayerActivity activity = active::contains;

    private final SignUpAbandonService service = new SignUpAbandonService(users, identities, refreshTokens, codes,
            List.of(activity), mock(CurrentUserPort.class), events, Clock.fixed(NOW, ZoneOffset.UTC),
            new AccountProperties(Duration.ofDays(30), Duration.ofDays(30)), TransactionOperations.withoutTransaction());

    private User signUp(String login, OffsetDateTime createdAt) {
        User user = User.provision(login, login + "@example.com", Language.EN);
        ReflectionTestUtils.setField(user, "createdAt", createdAt);
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        return user;
    }

    @Test
    void anOldSignUpThatNeverChoseANicknameIsRemovedLikeAnAbandonedOne() {
        User forgotten = signUp("forgotten", CUTOFF.minusDays(1));
        when(users.findUnfinishedSignUpsCreatedBefore(CUTOFF)).thenReturn(List.of(forgotten.getId()));

        assertThat(service.removeAbandoned()).isEqualTo(1);

        verify(refreshTokens).deleteAllOfUser(forgotten.getId());
        verify(identities).deleteAllOfUser(forgotten.getId());
        verify(users).delete(forgotten);
        verify(events).publishEvent(new UserDeletedEvent(forgotten.getId(), NOW));
    }

    @Test
    void aPlayerWhoChoseANicknameSinceTheQueryIsLeftAlone() {
        User late = signUp("late", CUTOFF.minusDays(1));
        late.changeLogin("chosen", OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC));
        when(users.findUnfinishedSignUpsCreatedBefore(CUTOFF)).thenReturn(List.of(late.getId()));

        assertThat(service.removeAbandoned()).isZero();

        verify(users, never()).delete(any(User.class));
    }

    @Test
    void anAccountWithAnyActivityIsNeverRemovedEvenWithoutANickname() {
        User bettor = signUp("bettor", CUTOFF.minusDays(1));
        active.add(bettor.getId());
        when(users.findUnfinishedSignUpsCreatedBefore(CUTOFF)).thenReturn(List.of(bettor.getId()));

        assertThat(service.removeAbandoned()).isZero();

        verify(users, never()).delete(any(User.class));
    }

    @Test
    void theCutoffIsTheConfiguredAgeBackFromNow() {
        when(users.findUnfinishedSignUpsCreatedBefore(any())).thenReturn(List.of());

        service.removeAbandoned();

        verify(users).findUnfinishedSignUpsCreatedBefore(CUTOFF);
    }
}
