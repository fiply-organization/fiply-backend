package com.typer.users.internal.identity;

import com.typer.users.internal.domain.EmailLoginCode;
import com.typer.users.internal.domain.EmailLoginCodeRepository;
import com.typer.users.internal.identity.exception.InvalidCredentialsException;
import lombok.RequiredArgsConstructor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EmailCodeService {

    private static final int MAX_ATTEMPTS = 5;

    private final EmailLoginCodeRepository repository;
    private final EmailCodeAttempts attempts;
    private final AuthProperties properties;
    private final JavaMailSender mailSender;
    private final Clock clock;

    @Transactional
    public void start(String email) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        String code = replacePendingCode(email, EmailCodePurpose.LOGIN, now,
                (hash, expiresAt) -> EmailLoginCode.issueForLogin(email, hash, now, expiresAt));
        send(email, "Your sign-in code", "Your sign-in code is " + code);
    }

    @Transactional
    public void startEmailChange(String email, UUID userId) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        String code = replacePendingCode(email, EmailCodePurpose.EMAIL_CHANGE, now,
                (hash, expiresAt) -> EmailLoginCode.issueForEmailChange(email, userId, hash, now, expiresAt));
        send(email, "Confirm your new email address", "Your confirmation code is " + code);
    }

    public VerifiedIdentity verify(String email, String code) {
        consume(email, code, EmailCodePurpose.LOGIN, null);
        return new VerifiedIdentity(Provider.EMAIL, email, email, true);
    }

    public void confirmEmailChange(String email, String code, UUID userId) {
        consume(email, code, EmailCodePurpose.EMAIL_CHANGE, userId);
    }

    private String replacePendingCode(String email, EmailCodePurpose purpose, OffsetDateTime now,
                                      CodeFactory factory) {
        repository.findByEmailAndPurposeAndConsumedAtIsNull(email, purpose).forEach(pending -> pending.consume(now));
        String code = Tokens.sixDigitCode();
        repository.save(factory.create(Tokens.sha256Hex(code), now.plus(properties.emailCodeTtl())));
        return code;
    }

    private void consume(String email, String code, EmailCodePurpose purpose, UUID userId) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        EmailLoginCode entry = repository
                .findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(email, purpose)
                .orElseThrow(EmailCodeService::rejected);
        if (!entry.isUsable(now, MAX_ATTEMPTS) || (userId != null && !entry.belongsTo(userId))) {
            throw rejected();
        }
        if (!entry.matches(Tokens.sha256Hex(code))) {
            attempts.countFailure(entry.getId());
            throw rejected();
        }
        entry.consume(now);
        repository.save(entry);
    }

    private static InvalidCredentialsException rejected() {
        return new InvalidCredentialsException("Invalid or expired code");
    }

    private void send(String to, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.mailFrom());
        message.setTo(to);
        message.setSubject(subject);
        message.setText(body + "\nIt expires in " + properties.emailCodeTtl().toMinutes() + " minutes.");
        mailSender.send(message);
    }

    @FunctionalInterface
    private interface CodeFactory {

        EmailLoginCode create(String codeHash, OffsetDateTime expiresAt);
    }
}
