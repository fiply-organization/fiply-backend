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

@Service
@RequiredArgsConstructor
public class EmailCodeService {

    private static final int MAX_ATTEMPTS = 5;

    private final EmailLoginCodeRepository repository;
    private final AuthProperties properties;
    private final JavaMailSender mailSender;
    private final Clock clock;

    @Transactional
    public void start(String email) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        repository.findByEmailAndConsumedAtIsNull(email).forEach(code -> code.consume(now));
        String code = Tokens.sixDigitCode();
        repository.save(EmailLoginCode.issue(email, Tokens.sha256Hex(code), now, now.plus(properties.emailCodeTtl())));
        sendCode(email, code);
    }

    public VerifiedIdentity verify(String email, String code) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        EmailLoginCode entry = repository.findFirstByEmailAndConsumedAtIsNullOrderByCreatedAtDesc(email)
                .orElseThrow(() -> new InvalidCredentialsException("Invalid or expired code"));
        if (!entry.isUsable(now, MAX_ATTEMPTS)) {
            throw new InvalidCredentialsException("Invalid or expired code");
        }
        if (!entry.matches(Tokens.sha256Hex(code))) {
            entry.recordFailedAttempt();
            repository.save(entry);
            throw new InvalidCredentialsException("Invalid or expired code");
        }
        entry.consume(now);
        repository.save(entry);
        return new VerifiedIdentity(Provider.EMAIL, email, email, true);
    }

    private void sendCode(String email, String code) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.mailFrom());
        message.setTo(email);
        message.setSubject("Your sign-in code");
        message.setText("Your sign-in code is " + code + "\nIt expires in "
                + properties.emailCodeTtl().toMinutes() + " minutes.");
        mailSender.send(message);
    }
}
