package com.typer.users.internal.identity;

import com.typer.users.internal.domain.MagicLinkToken;
import com.typer.users.internal.domain.MagicLinkTokenRepository;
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
public class MagicLinkService {

    private final MagicLinkTokenRepository repository;
    private final AuthProperties properties;
    private final JavaMailSender mailSender;
    private final Clock clock;

    @Transactional
    public void start(String email) {
        String raw = Tokens.random();
        OffsetDateTime now = OffsetDateTime.now(clock);
        repository.save(MagicLinkToken.issue(email, Tokens.sha256Hex(raw), now, now.plus(properties.magicLinkTtl())));
        sendLink(email, raw);
    }

    @Transactional
    public VerifiedIdentity verify(String rawToken) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        MagicLinkToken token = repository.findByTokenHash(Tokens.sha256Hex(rawToken))
                .orElseThrow(() -> new InvalidCredentialsException("Invalid or expired magic link"));
        if (!token.isUsable(now)) {
            throw new InvalidCredentialsException("Invalid or expired magic link");
        }
        token.consume(now);
        return new VerifiedIdentity(Provider.EMAIL, token.getEmail(), token.getEmail(), true);
    }

    private void sendLink(String email, String rawToken) {
        String separator = properties.magicLinkBaseUrl().contains("?") ? "&" : "?";
        String link = properties.magicLinkBaseUrl() + separator + "token=" + rawToken;
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.mailFrom());
        message.setTo(email);
        message.setSubject("Your sign-in link");
        message.setText("Tap to sign in: " + link + "\nThis link expires in "
                + properties.magicLinkTtl().toMinutes() + " minutes.");
        mailSender.send(message);
    }
}
