package com.typer.users.internal.identity;

import com.typer.users.internal.domain.MagicLinkToken;
import com.typer.users.internal.domain.MagicLinkTokenRepository;
import com.typer.users.internal.identity.exception.InvalidCredentialsException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MagicLinkServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-18T10:00:00Z");
    private static final String EMAIL = "jan@example.com";

    @Mock
    MagicLinkTokenRepository repository;
    @Mock
    JavaMailSender mailSender;

    private final AuthProperties properties = new AuthProperties("iss", Duration.ofMinutes(15),
            Duration.ofDays(30), Duration.ofMinutes(10), "typerapp://auth/magic", "no-reply@typer.test", null);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private MagicLinkService service() {
        return new MagicLinkService(repository, properties, mailSender, clock);
    }

    @Test
    void start_persistsHashedTokenAndSendsLink() {
        when(repository.save(any(MagicLinkToken.class))).thenAnswer(i -> i.getArgument(0));

        service().start(EMAIL);

        ArgumentCaptor<MagicLinkToken> tokenCaptor = ArgumentCaptor.forClass(MagicLinkToken.class);
        verify(repository).save(tokenCaptor.capture());
        assertThat(tokenCaptor.getValue().getEmail()).isEqualTo(EMAIL);
        assertThat(tokenCaptor.getValue().getExpiresAt())
                .isEqualTo(OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).plusMinutes(10));

        ArgumentCaptor<SimpleMailMessage> mailCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(mailCaptor.capture());
        assertThat(mailCaptor.getValue().getTo()).containsExactly(EMAIL);
        assertThat(mailCaptor.getValue().getText()).contains("typerapp://auth/magic?token=");
    }

    @Test
    void verify_consumesUsableTokenAndReturnsEmailIdentity() {
        MagicLinkToken token = MagicLinkToken.issue(EMAIL, "hash",
                OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC),
                OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).plusMinutes(5));
        when(repository.findByTokenHash(any())).thenReturn(Optional.of(token));

        VerifiedIdentity identity = service().verify("raw");

        assertThat(identity.provider()).isEqualTo(Provider.EMAIL);
        assertThat(identity.subject()).isEqualTo(EMAIL);
        assertThat(identity.email()).isEqualTo(EMAIL);
        assertThat(identity.emailVerified()).isTrue();
        assertThat(token.getConsumedAt()).isNotNull();
    }

    @Test
    void verify_onExpiredToken_throws() {
        MagicLinkToken expired = MagicLinkToken.issue(EMAIL, "hash",
                OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).minusMinutes(30),
                OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).minusMinutes(20));
        when(repository.findByTokenHash(any())).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> service().verify("raw")).isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void verify_onUnknownToken_throws() {
        when(repository.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().verify("raw")).isInstanceOf(InvalidCredentialsException.class);
    }
}
