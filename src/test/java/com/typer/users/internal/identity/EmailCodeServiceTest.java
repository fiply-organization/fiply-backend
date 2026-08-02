package com.typer.users.internal.identity;

import com.typer.users.internal.domain.EmailLoginCode;
import com.typer.users.internal.domain.EmailLoginCodeRepository;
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
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailCodeServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-18T10:00:00Z");
    private static final String EMAIL = "jan@example.com";

    @Mock
    EmailLoginCodeRepository repository;
    @Mock
    JavaMailSender mailSender;

    private final AuthProperties properties = new AuthProperties("iss", Duration.ofMinutes(15),
            Duration.ofDays(30), Duration.ofMinutes(10), "no-reply@typer.test", null, new AuthProperties.Cookie(true, "Strict"));
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private EmailCodeService service() {
        return new EmailCodeService(repository, properties, mailSender, clock);
    }

    private static OffsetDateTime now() {
        return OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC);
    }

    @Test
    void start_persistsHashedCodeAndEmailsIt() {
        when(repository.findByEmailAndConsumedAtIsNull(EMAIL)).thenReturn(List.of());
        when(repository.save(any(EmailLoginCode.class))).thenAnswer(i -> i.getArgument(0));

        service().start(EMAIL);

        ArgumentCaptor<EmailLoginCode> codeCaptor = ArgumentCaptor.forClass(EmailLoginCode.class);
        verify(repository).save(codeCaptor.capture());
        assertThat(codeCaptor.getValue().getEmail()).isEqualTo(EMAIL);
        assertThat(codeCaptor.getValue().getExpiresAt()).isEqualTo(now().plusMinutes(10));

        ArgumentCaptor<SimpleMailMessage> mailCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(mailCaptor.capture());
        assertThat(mailCaptor.getValue().getTo()).containsExactly(EMAIL);
        assertThat(mailCaptor.getValue().getText()).matches("(?s).*\\b\\d{6}\\b.*");
    }

    @Test
    void verify_acceptsCorrectCodeAndConsumesIt() {
        EmailLoginCode code = EmailLoginCode.issue(EMAIL, Tokens.sha256Hex("123456"), now(), now().plusMinutes(5));
        when(repository.findFirstByEmailAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL)).thenReturn(Optional.of(code));

        VerifiedIdentity identity = service().verify(EMAIL, "123456");

        assertThat(identity.provider()).isEqualTo(Provider.EMAIL);
        assertThat(identity.subject()).isEqualTo(EMAIL);
        assertThat(identity.emailVerified()).isTrue();
        assertThat(code.getConsumedAt()).isNotNull();
    }

    @Test
    void verify_wrongCode_recordsAttemptAndThrows() {
        EmailLoginCode code = EmailLoginCode.issue(EMAIL, Tokens.sha256Hex("123456"), now(), now().plusMinutes(5));
        when(repository.findFirstByEmailAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL)).thenReturn(Optional.of(code));

        assertThatThrownBy(() -> service().verify(EMAIL, "000000"))
                .isInstanceOf(InvalidCredentialsException.class);

        assertThat(code.getAttempts()).isEqualTo(1);
        verify(repository).save(code);
    }

    @Test
    void verify_tooManyAttempts_throws() {
        EmailLoginCode code = EmailLoginCode.issue(EMAIL, Tokens.sha256Hex("123456"), now(), now().plusMinutes(5));
        for (int i = 0; i < 5; i++) {
            code.recordFailedAttempt();
        }
        when(repository.findFirstByEmailAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL)).thenReturn(Optional.of(code));

        assertThatThrownBy(() -> service().verify(EMAIL, "123456"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void verify_expiredCode_throws() {
        EmailLoginCode expired = EmailLoginCode.issue(EMAIL, Tokens.sha256Hex("123456"),
                now().minusMinutes(30), now().minusMinutes(20));
        when(repository.findFirstByEmailAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL)).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> service().verify(EMAIL, "123456"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void verify_noCode_throws() {
        when(repository.findFirstByEmailAndConsumedAtIsNullOrderByCreatedAtDesc(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().verify(EMAIL, "123456"))
                .isInstanceOf(InvalidCredentialsException.class);
    }
}
