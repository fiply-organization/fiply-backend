package com.typer.users.internal;

import com.typer.shared.PersonalDataContributor;
import com.typer.users.internal.domain.User;
import com.typer.users.internal.domain.UserRepository;
import com.typer.users.internal.identity.AuthProperties;
import com.typer.users.internal.port.CurrentUserPort;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccountExportService {

    private static final String DOWNLOAD_PATH = "/api/account-export/";

    private final UserRepository userRepository;
    private final CurrentUserPort currentUserPort;
    private final List<PersonalDataContributor> contributors;
    private final AccountExportLinks links;
    private final AccountExportProperties properties;
    private final AuthProperties authProperties;
    private final JavaMailSender mailSender;
    private final MessageSource messages;
    private final Clock clock;

    public void requestLink() {
        UUID userId = currentUserPort.currentUserId();
        User user = userRepository.findById(userId)
                .filter(found -> !found.isDeleted())
                .orElseThrow(ExportLinkNotFoundException::new);
        Optional<Duration> coolingDown = links.startCooldown(userId);
        if (coolingDown.isPresent()) {
            throw new ExportRequestedTooSoonException(coolingDown.get());
        }
        String token = links.issue(userId);
        try {
            send(user, token);
        } catch (RuntimeException e) {
            links.revoke(token);
            links.cancelCooldown(userId);
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public AccountExport download(String token) {
        UUID userId = links.resolve(token).orElseThrow(ExportLinkNotFoundException::new);
        User user = userRepository.findById(userId)
                .filter(found -> !found.isDeleted())
                .orElseThrow(ExportLinkNotFoundException::new);
        return export(user);
    }

    AccountExport export(User user) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (PersonalDataContributor contributor : contributors) {
            PersonalDataContributor.PersonalDataSection section = contributor.exportFor(user.getId());
            data.put(section.name(), section.data());
        }
        return new AccountExport(
                OffsetDateTime.now(clock),
                new AccountExport.Account(
                        user.getId().toString(),
                        user.getLogin(),
                        user.getEmail(),
                        user.getAvatarUrl(),
                        user.getLanguage().name(),
                        user.getPoints(),
                        user.getCreatedAt()),
                data);
    }

    private void send(User user, String token) {
        Locale locale = user.getLanguage().locale();
        String link = stripTrailingSlash(properties.linkBase()) + DOWNLOAD_PATH + token;
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(authProperties.mailFrom());
        message.setTo(user.getEmail());
        message.setSubject(messages.getMessage("mail.export.subject", null, locale));
        message.setText(messages.getMessage("mail.export.body",
                new Object[]{link, properties.linkTtl().toHours()}, locale));
        mailSender.send(message);
    }

    private static String stripTrailingSlash(String base) {
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }
}
