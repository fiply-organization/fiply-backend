package com.fiply.petitions.internal;

import com.fiply.IntegrationTest;
import com.fiply.config.mail.BrandedMail;
import com.fiply.config.mail.MailQueue;
import com.fiply.petitions.internal.domain.PetitionSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@IntegrationTest
class PetitionIntegrationTest {

    private static final String PETITION = "lewandowski-2020";

    @Autowired
    PetitionService petitionService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @MockitoBean
    MailQueue mailQueue;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from petition_signatures where email like '%@petition.test'");
    }

    @Test
    void aSignatureCountsOnlyOnceTheEmailedLinkConfirmsIt() {
        long before = petitionService.count(PETITION);

        petitionService.sign(PETITION, "  Ala@Petition.TEST ", signer("pl", false));
        BrandedMail mail = lastMail();

        assertThat(petitionService.count(PETITION)).isEqualTo(before);
        assertThat(mail.to()).isEqualTo("ala@petition.test");
        assertThat(mail.locale()).isEqualTo(Locale.of("pl"));
        assertThat(mail.action().url()).startsWith("https://fiply.app/lewandowski-zlota-pilka-2020?confirm=");
        assertThat(mail.notes()).anySatisfy(note -> assertThat(note)
                .contains("https://fiply.app/lewandowski-zlota-pilka-2020?withdraw=" + token(mail)));

        petitionService.confirm(token(mail));
        petitionService.confirm(token(mail));

        assertThat(petitionService.count(PETITION)).isEqualTo(before + 1);
    }

    @Test
    void theEnglishPageGetsAnEnglishEmailPointingBackAtIt() {
        petitionService.sign(PETITION, "bob@petition.test", signer("EN", false));

        BrandedMail mail = lastMail();
        assertThat(mail.locale()).isEqualTo(Locale.ENGLISH);
        assertThat(mail.action().url()).startsWith("https://fiply.app/en/lewandowski-ballon-dor-2020?confirm=");
        assertThat(stored("bob@petition.test")).containsEntry("language", "en");
    }

    @Test
    void theDetailsAndBothConsentsAreKeptWithTheVersionOfTheirWording() {
        petitionService.sign(PETITION, "cela@petition.test",
                new PetitionSignature.Signer("  Cela ", "pl", "  ", "pl", true));

        assertThat(stored("cela@petition.test"))
                .containsEntry("display_name", "Cela")
                .containsEntry("country", "PL")
                .containsEntry("city", null)
                .containsEntry("marketing_consent", true)
                .containsEntry("consent_version", Petition.LEWANDOWSKI_2020.consentVersion());
    }

    @Test
    void signingAgainSoonSendsNoSecondEmailAndAConfirmedSignatureIsLeftAlone() {
        petitionService.sign(PETITION, "dawid@petition.test", signer("pl", false));
        petitionService.sign(PETITION, "dawid@petition.test", signer("pl", true));
        verify(mailQueue, times(1)).enqueue(any());

        jdbcTemplate.update("update petition_signatures set confirmation_sent_at = now() - interval '11 minutes' "
                + "where email = 'dawid@petition.test'");
        petitionService.sign(PETITION, "dawid@petition.test", signer("en", true));
        BrandedMail fresh = lastMail();
        assertThat(stored("dawid@petition.test"))
                .containsEntry("language", "en")
                .containsEntry("marketing_consent", true);

        petitionService.confirm(token(fresh));
        clearInvocations(mailQueue);
        jdbcTemplate.update("update petition_signatures set confirmation_sent_at = now() - interval '11 minutes' "
                + "where email = 'dawid@petition.test'");
        petitionService.sign(PETITION, "dawid@petition.test", signer("pl", false));

        verify(mailQueue, never()).enqueue(any());
        assertThat(stored("dawid@petition.test")).containsEntry("marketing_consent", true);
    }

    @Test
    void aLinkFromAnEarlierEmailStopsWorkingOnceAFreshOneIsSent() {
        petitionService.sign(PETITION, "ewa@petition.test", signer("pl", false));
        String first = token(lastMail());
        jdbcTemplate.update("update petition_signatures set confirmation_sent_at = now() - interval '11 minutes' "
                + "where email = 'ewa@petition.test'");
        clearInvocations(mailQueue);
        petitionService.sign(PETITION, "ewa@petition.test", signer("pl", false));

        assertThatThrownBy(() -> petitionService.confirm(first)).isInstanceOf(UnknownSignatureLinkException.class);
        petitionService.confirm(token(lastMail()));
    }

    @Test
    void anExpiredLinkNoLongerConfirmsAndTheCleanupDeletesTheSignature() {
        petitionService.sign(PETITION, "filip@petition.test", signer("pl", false));
        String token = token(lastMail());
        jdbcTemplate.update("update petition_signatures set confirmation_sent_at = now() - interval '8 days' "
                + "where email = 'filip@petition.test'");

        assertThatThrownBy(() -> petitionService.confirm(token)).isInstanceOf(UnknownSignatureLinkException.class);
        assertThat(petitionService.removeUnconfirmed()).isGreaterThanOrEqualTo(1);
        assertThat(count("filip@petition.test")).isZero();
    }

    @Test
    void theCleanupKeepsConfirmedSignaturesHoweverOld() {
        petitionService.sign(PETITION, "gosia@petition.test", signer("pl", false));
        petitionService.confirm(token(lastMail()));
        jdbcTemplate.update("update petition_signatures set confirmation_sent_at = now() - interval '300 days' "
                + "where email = 'gosia@petition.test'");

        petitionService.removeUnconfirmed();

        assertThat(count("gosia@petition.test")).isOne();
    }

    @Test
    void withdrawingDeletesTheSignatureConfirmedOrNot() {
        long before = petitionService.count(PETITION);
        petitionService.sign(PETITION, "henryk@petition.test", signer("pl", true));
        String token = token(lastMail());
        petitionService.confirm(token);

        petitionService.withdraw(token);

        assertThat(count("henryk@petition.test")).isZero();
        assertThat(petitionService.count(PETITION)).isEqualTo(before);
        assertThatThrownBy(() -> petitionService.withdraw(token)).isInstanceOf(UnknownSignatureLinkException.class);
    }

    @Test
    void anUnknownPetitionOrCountryIsRefusedAndNothingIsSent() {
        assertThatThrownBy(() -> petitionService.sign("messi-2020", "ida@petition.test", signer("pl", false)))
                .isInstanceOf(UnknownPetitionException.class);
        assertThatThrownBy(() -> petitionService.sign(PETITION, "ida@petition.test",
                new PetitionSignature.Signer("Ida", "XX", null, "pl", false)))
                .isInstanceOf(InvalidSignatureException.class);
        assertThatThrownBy(() -> petitionService.count("messi-2020")).isInstanceOf(UnknownPetitionException.class);

        verify(mailQueue, never()).enqueue(any());
        assertThat(count("ida@petition.test")).isZero();
    }

    private static PetitionSignature.Signer signer(String language, boolean marketingConsent) {
        return new PetitionSignature.Signer("Ala", "pl", "Kraków", language, marketingConsent);
    }

    private BrandedMail lastMail() {
        ArgumentCaptor<BrandedMail> captor = ArgumentCaptor.forClass(BrandedMail.class);
        verify(mailQueue, atLeastOnce()).enqueue(captor.capture());
        return captor.getValue();
    }

    private static String token(BrandedMail mail) {
        String url = mail.action().url();
        return url.substring(url.indexOf("?confirm=") + "?confirm=".length());
    }

    private Map<String, Object> stored(String email) {
        return jdbcTemplate.queryForMap("select * from petition_signatures where email = ?", email);
    }

    private int count(String email) {
        Integer found = jdbcTemplate.queryForObject("select count(*) from petition_signatures where email = ?",
                Integer.class, email);
        return found == null ? 0 : found;
    }
}
