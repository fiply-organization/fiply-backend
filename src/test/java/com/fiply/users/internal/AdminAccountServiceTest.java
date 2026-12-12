package com.fiply.users.internal;

import com.fiply.users.internal.domain.Language;
import com.fiply.users.internal.domain.RefreshTokenRepository;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.domain.UserIdentityRepository;
import com.fiply.users.internal.identity.EmailCodeService;
import com.fiply.config.mail.MailQueue;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.MessageSource;
import com.fiply.users.internal.domain.UserStatus;
import com.fiply.users.internal.identity.SuspendedAccounts;
import com.fiply.users.internal.port.CurrentUserPort;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminAccountServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
    private final SuspendedAccounts suspendedAccounts = mock(SuspendedAccounts.class);
    private final CurrentUserPort currentUserPort = mock(CurrentUserPort.class);
    private final AdminAccountService service = new AdminAccountService(userRepository,
            mock(UserIdentityRepository.class), refreshTokenRepository, mock(AccountDeletion.class), suspendedAccounts,
            currentUserPort, mock(EmailCodeService.class), mock(MailQueue.class), mock(MessageSource.class),
            mock(ApplicationEventPublisher.class), Clock.fixed(Instant.parse("2026-11-10T12:00:00Z"), ZoneOffset.UTC));

    @BeforeEach
    void openTransaction() {
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void closeTransaction() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void aRedisOutageAfterTheCommitDoesNotTurnAFinishedSuspensionIntoAnError() {
        User target = User.provision("target", "target@example.com", Language.PL);
        when(currentUserPort.currentUserId()).thenReturn(UUID.randomUUID());
        when(userRepository.findById(target.getId())).thenReturn(Optional.of(target));
        when(refreshTokenRepository.findByUserIdAndRevokedAtIsNull(target.getId())).thenReturn(List.of());
        doThrow(new RedisConnectionFailureException("Redis is down")).when(suspendedAccounts).mark(any());

        service.suspend(target.getId(), "spam", null);

        assertThat(target.getStatus()).isEqualTo(UserStatus.SUSPENDED);
        assertThatCode(() -> TransactionSynchronizationManager.getSynchronizations()
                .forEach(TransactionSynchronization::afterCommit))
                .doesNotThrowAnyException();
    }
}
