package com.typer.users.internal.mail;

import com.typer.users.internal.identity.AuthProperties;
import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MailOutboxTest {

    private static final Locale POLISH = Locale.of("pl");

    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private final MailOutbox outbox = new MailOutbox(mailSender, authProperties(),
            new MailProperties("Fiply", "https://fiply.app", "https://fiply.app/static/icon-192.png"), messages());

    private static AuthProperties authProperties() {
        return new AuthProperties("iss", Duration.ofMinutes(15), Duration.ofDays(30), Duration.ofMinutes(10),
                Duration.ofMinutes(30), "noreply@fiply.app", null,
                new AuthProperties.CodeSends(5, Duration.ofHours(1), Duration.ofSeconds(60)),
                new AuthProperties.Cookie(true, "Strict"));
    }

    private static ResourceBundleMessageSource messages() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        return source;
    }

    private MimeMessage sent(BrandedMail mail) throws Exception {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        outbox.send(mail);
        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(captor.capture());
        MimeMessage message = captor.getValue();
        message.saveChanges();
        return message;
    }

    private static List<String> parts(Part part, String type) throws Exception {
        List<String> found = new ArrayList<>();
        if (part.isMimeType(type)) {
            found.add((String) part.getContent());
        } else if (part.getContent() instanceof Multipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) {
                BodyPart child = multipart.getBodyPart(i);
                found.addAll(parts(child, type));
            }
        }
        return found;
    }

    private static BrandedMail code() {
        return BrandedMail.withCode("jan@example.com", POLISH, "Twój kod logowania do Fiply", "Zaloguj się do Fiply",
                "Wpisz ten kod w aplikacji, żeby się zalogować.", "113403", List.of("Kod wygasa za 10 min."));
    }

    @Test
    void theSenderShowsTheBrandNameInsteadOfABareAddress() throws Exception {
        MimeMessage message = sent(code());

        InternetAddress from = (InternetAddress) message.getFrom()[0];
        assertThat(from.getPersonal()).isEqualTo("Fiply");
        assertThat(from.getAddress()).isEqualTo("noreply@fiply.app");
        assertThat(message.getSubject()).isEqualTo("Twój kod logowania do Fiply");
    }

    @Test
    void theMailCarriesAPlainTextAndABrandedHtmlVersionOfTheSameCode() throws Exception {
        MimeMessage message = sent(code());

        assertThat(parts(message, "text/plain")).singleElement().asString()
                .contains("113403", "Kod wygasa za 10 min.", "https://fiply.app");
        assertThat(parts(message, "text/html")).singleElement().asString()
                .contains("113403", "https://fiply.app/static/icon-192.png", "Zaloguj się do Fiply", "lang=\"pl\"")
                .doesNotContain("{{");
    }

    @Test
    void aLinkMailGetsAButtonAndTheBareLinkForClientsThatDropButtons() {
        BrandedMail mail = BrandedMail.withAction("jan@example.com", Locale.ENGLISH, "Your data export",
                "Your data is ready", "Everything we hold about you is waiting in a JSON file.",
                new BrandedMail.Action("Download my data", "https://dev-api.fiply.app/api/account-export/abc"),
                List.of("The link works for 24 hours."));

        String html = outbox.html(mail);

        assertThat(html).contains("href=\"https://dev-api.fiply.app/api/account-export/abc\"", "Download my data",
                "If the button does not work").doesNotContain("{{");
    }

    @Test
    void textFromOutsideIsEscapedSoItCannotTurnIntoMarkup() {
        BrandedMail mail = BrandedMail.withCode("jan@example.com", Locale.ENGLISH, "s", "<b>heading</b>", "intro",
                "113403", List.of("<script>alert(1)</script>"));

        assertThat(outbox.html(mail)).doesNotContain("<script>", "<b>heading</b>").contains("&lt;script&gt;");
    }
}
