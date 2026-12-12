package com.fiply.petitions.internal;

import com.fiply.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
class AdminPetitionIntegrationTest {

    private static final String PETITION = "lewandowski-2020";

    @Autowired
    AdminPetitionService petitionService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from petition_signatures where email like '%@admin-petition.test'");
    }

    private void signature(String email, String name, boolean confirmed, boolean marketing) {
        jdbcTemplate.update("""
                insert into petition_signatures (id, petition, email, display_name, country, city, language,
                                                 marketing_consent, consent_version, token_hash, signed_at,
                                                 confirmation_sent_at, confirmed_at)
                values (?, ?, ?, ?, 'PL', null, 'pl', ?, '2026-10-29', ?, now(), now(), ?)
                """, UUID.randomUUID(), PETITION, email, name, marketing, UUID.randomUUID().toString(),
                confirmed ? java.sql.Timestamp.from(java.time.Instant.now()) : null);
    }

    @Test
    void onlyConfirmedSignaturesAreListedAndAFormulaNeverReachesTheSpreadsheet() {
        signature("ola@admin-petition.test", "=HYPERLINK(\"x\")", true, true);
        signature("piotr@admin-petition.test", "Piotr \"P\"", true, false);
        signature("waiting@admin-petition.test", "Waiting", false, false);

        AdminPetitionService.Page page = petitionService.signatures(PETITION, 0, 500);
        String csv = petitionService.csv(PETITION);

        assertThat(page.signatures()).extracting(AdminPetitionService.Signature::email)
                .contains("ola@admin-petition.test", "piotr@admin-petition.test")
                .doesNotContain("waiting@admin-petition.test");
        assertThat(csv).startsWith("email,display_name,");
        assertThat(csv).contains("\"'=HYPERLINK(\"\"x\"\")\"");
        assertThat(csv).contains("\"Piotr \"\"P\"\"\"");
        assertThat(csv).doesNotContain("waiting@admin-petition.test");
        assertThat(petitionService.summaries()).filteredOn(summary -> summary.slug().equals(PETITION))
                .singleElement()
                .satisfies(summary -> assertThat(summary.marketingConsent()).isPositive());
        assertThatThrownBy(() -> petitionService.csv("no-such-petition")).isInstanceOf(UnknownPetitionException.class);
    }
}
