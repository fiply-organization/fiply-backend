package com.typer.users.internal.mail;

import com.typer.users.internal.identity.AuthProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.MessageSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@EnableConfigurationProperties(MailProperties.class)
public class MailOutbox {

    private final JavaMailSender mailSender;
    private final AuthProperties authProperties;
    private final MailProperties properties;
    private final MessageSource messages;
    private final String layout;
    private final String codeBlock;
    private final String buttonBlock;
    private final String noteBlock;

    public MailOutbox(JavaMailSender mailSender, AuthProperties authProperties, MailProperties properties,
                      MessageSource messages) {
        this.mailSender = mailSender;
        this.authProperties = authProperties;
        this.properties = properties;
        this.messages = messages;
        this.layout = resource("mail/layout.html");
        this.codeBlock = resource("mail/code.html");
        this.buttonBlock = resource("mail/button.html");
        this.noteBlock = resource("mail/note.html");
    }

    public void send(BrandedMail mail) {
        MimeMessage message = mailSender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
                    StandardCharsets.UTF_8.name());
            helper.setFrom(authProperties.mailFrom(), properties.fromName());
            helper.setTo(mail.to());
            helper.setSubject(mail.subject());
            helper.setText(text(mail), html(mail));
        } catch (MessagingException | UnsupportedEncodingException e) {
            throw new MailPreparationException("Could not build the email", e);
        }
        mailSender.send(message);
    }

    String html(BrandedMail mail) {
        String highlight = mail.code() != null
                ? fill(codeBlock, Map.of("code", mail.code()))
                : fill(buttonBlock, Map.of(
                        "url", mail.action().url(),
                        "label", mail.action().label(),
                        "fallback", message("mail.linkFallback", mail)));
        String notes = mail.notes().stream()
                .map(note -> fill(noteBlock, Map.of("note", note)))
                .collect(Collectors.joining());
        return fill(layout, Map.of(
                "lang", mail.locale().getLanguage(),
                "subject", mail.subject(),
                "preheader", mail.intro(),
                "logoUrl", properties.logoUrl(),
                "siteUrl", properties.siteUrl(),
                "siteHost", host(properties.siteUrl()),
                "heading", mail.heading(),
                "intro", mail.intro(),
                "footer", message("mail.footer", mail)))
                .replace("{{highlight}}", highlight)
                .replace("{{notes}}", notes);
    }

    private String text(BrandedMail mail) {
        return mail.text() + System.lineSeparator() + System.lineSeparator() + "-- " + System.lineSeparator()
                + message("mail.footer", mail) + System.lineSeparator() + properties.siteUrl();
    }

    private String message(String key, BrandedMail mail) {
        return messages.getMessage(key, null, mail.locale());
    }

    private static String fill(String template, Map<String, String> values) {
        String result = template;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            result = result.replace("{{" + entry.getKey() + "}}",
                    HtmlUtils.htmlEscape(entry.getValue(), StandardCharsets.UTF_8.name()));
        }
        return result;
    }

    private static String host(String url) {
        String host = URI.create(url).getHost();
        return host == null ? url : host;
    }

    private static String resource(String path) {
        try {
            return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Missing mail template " + path, e);
        }
    }
}
