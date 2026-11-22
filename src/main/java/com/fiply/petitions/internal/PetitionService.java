package com.fiply.petitions.internal;

import com.fiply.config.mail.BrandedMail;
import com.fiply.config.mail.MailProperties;
import com.fiply.config.mail.MailQueue;
import com.fiply.petitions.internal.domain.PetitionSignature;
import com.fiply.petitions.internal.domain.PetitionSignatureRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.MessageSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
@EnableConfigurationProperties(PetitionProperties.class)
public class PetitionService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Set<String> COUNTRIES = Locale.getISOCountries(Locale.IsoCountryCode.PART1_ALPHA2);

    private final PetitionSignatureRepository signatures;
    private final MailQueue mailQueue;
    private final MailProperties mailProperties;
    private final MessageSource messages;
    private final PetitionProperties properties;
    private final TransactionOperations transactions;
    private final Clock clock;
    private final TurnstileCheck turnstileCheck;
    private final PetitionMailBudget mailBudget;

    @Transactional(readOnly = true)
    public long count(String slug) {
        return signatures.countByPetitionAndConfirmedAtIsNotNull(petition(slug).slug());
    }

    public void sign(String slug, String email, PetitionSignature.Signer signer, String captchaToken) {
        Petition petition = petition(slug);
        SignatureLanguage language = SignatureLanguage.parse(signer.language())
                .orElseThrow(() -> new InvalidSignatureException("Unknown language"));
        String country = signer.country().strip().toUpperCase(Locale.ROOT);
        if (!COUNTRIES.contains(country)) {
            throw new InvalidSignatureException("Unknown country code");
        }
        turnstileCheck.requirePassed(captchaToken);
        mailBudget.spendOne();
        String address = email.strip().toLowerCase(Locale.ROOT);
        PetitionSignature.Signer cleaned = new PetitionSignature.Signer(signer.displayName().strip(), country,
                blankToNull(signer.city()), language.name().toLowerCase(Locale.ROOT), signer.marketingConsent());
        String token = newToken();
        boolean send;
        try {
            send = Boolean.TRUE.equals(transactions.execute(status ->
                    record(petition, address, cleaned, hash(token))));
        } catch (DataIntegrityViolationException e) {
            return;
        }
        if (send) {
            mailQueue.enqueue(confirmationMail(petition, address, language, token));
        }
    }

    @Transactional
    public void confirm(String token) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        PetitionSignature signature = signatures.findByTokenHash(hash(token))
                .filter(found -> found.isConfirmed()
                        || found.getConfirmationSentAt().isAfter(now.minus(properties.confirmTtl())))
                .orElseThrow(UnknownSignatureLinkException::new);
        signature.confirm(now);
    }

    @Transactional
    public void withdraw(String token) {
        PetitionSignature signature = signatures.findByTokenHash(hash(token))
                .orElseThrow(UnknownSignatureLinkException::new);
        signatures.delete(signature);
    }

    @Transactional
    public int removeUnconfirmed() {
        return signatures.deleteUnconfirmedSentBefore(OffsetDateTime.now(clock).minus(properties.confirmTtl()));
    }

    private boolean record(Petition petition, String email, PetitionSignature.Signer signer, String tokenHash) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        Optional<PetitionSignature> existing = signatures.findByPetitionAndEmail(petition.slug(), email);
        if (existing.isEmpty()) {
            signatures.saveAndFlush(new PetitionSignature(petition.slug(), email, signer, petition.consentVersion(),
                    tokenHash, now));
            return true;
        }
        return signatures.resendIfDue(existing.get().getId(), signer.displayName(), signer.country(), signer.city(),
                signer.language(), signer.marketingConsent(), petition.consentVersion(), tokenHash, now,
                now.minus(properties.resendSpacing())) == 1;
    }

    private BrandedMail confirmationMail(Petition petition, String email, SignatureLanguage language, String token) {
        Locale locale = language.locale();
        String page = stripTrailingSlash(mailProperties.siteUrl()) + petition.page(language);
        long days = properties.confirmTtl().toDays();
        return BrandedMail.withAction(email, locale,
                messages.getMessage("mail.petition.subject", null, locale),
                messages.getMessage("mail.petition.heading", null, locale),
                messages.getMessage("mail.petition.intro." + petition.slug(), null, locale),
                new BrandedMail.Action(messages.getMessage("mail.petition.button", null, locale),
                        page + "?confirm=" + token),
                List.of(messages.getMessage("mail.petition.expiry", new Object[]{days}, locale),
                        messages.getMessage("mail.petition.withdraw", new Object[]{page + "?withdraw=" + token}, locale),
                        messages.getMessage("mail.petition.ignore", new Object[]{days}, locale)));
    }

    private static Petition petition(String slug) {
        return Petition.bySlug(slug).orElseThrow(UnknownPetitionException::new);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static String stripTrailingSlash(String base) {
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
