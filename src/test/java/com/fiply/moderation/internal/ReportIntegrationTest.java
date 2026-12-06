package com.fiply.moderation.internal;

import com.fiply.IntegrationTest;
import com.fiply.config.mail.BrandedMail;
import com.fiply.config.mail.MailQueue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@IntegrationTest
@Sql("/db/moderation-seed.sql")
class ReportIntegrationTest {

    private static final UUID ALA = UUID.fromString("40de0000-0000-0000-0000-000000000001");
    private static final UUID BARTEK = UUID.fromString("40de0000-0000-0000-0000-000000000002");
    private static final UUID CELINA = UUID.fromString("40de0000-0000-0000-0000-000000000003");
    private static final UUID DELETED = UUID.fromString("40de0000-0000-0000-0000-000000000004");

    @Autowired
    ReportService reportService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @MockitoBean
    MailQueue mailQueue;

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("delete from player_reports where reporter_id::text like '40de%' "
                + "or reported_id::text like '40de%'");
    }

    @Test
    void eachReasonIsKeptAndTheSameReasonAgainIsNotDuplicated() {
        signedInAs(ALA);
        reportService.report(BARTEK, ReportReason.SPAM);
        reportService.report(BARTEK, ReportReason.HARASSMENT);
        reportService.report(BARTEK, ReportReason.SPAM);

        List<ReportView> reports = ours(reportService.recent(ReportStatus.ALL, 100));

        assertThat(reports).extracting(ReportView::reason)
                .containsExactlyInAnyOrder(ReportReason.SPAM, ReportReason.HARASSMENT);
        assertThat(reports).extracting(ReportView::reporterLogin).containsOnly("md_ala");
        assertThat(reports).extracting(ReportView::reportedLogin).containsOnly("md_bartek");
        assertThat(reports).extracting(ReportView::reportsAgainstPlayer)
                .as("one reporter counts once, whatever the number of reasons")
                .containsOnly(1L);
    }

    @Test
    void aNewReportMailsTheModeratorsAndARepeatDoesNot() {
        signedInAs(ALA);
        reportService.report(BARTEK, ReportReason.HARASSMENT);

        ArgumentCaptor<BrandedMail> sent = ArgumentCaptor.forClass(BrandedMail.class);
        verify(mailQueue).enqueue(sent.capture());
        UUID reportId = ours(reportService.recent(ReportStatus.ALL, 100)).getFirst().id();
        BrandedMail alert = sent.getValue();
        assertThat(alert.to()).isEqualTo("contact@fiply.app");
        assertThat(alert.text()).contains("HARASSMENT", reportId.toString(), BARTEK.toString())
                .as("ids and the reason are enough to find the report; no nickname, no reporter")
                .doesNotContain("md_bartek", "md_ala", ALA.toString());
        assertThat(alert.action().url()).endsWith("/admin#reports");

        reportService.report(BARTEK, ReportReason.HARASSMENT);
        verify(mailQueue, times(1)).enqueue(any());

        signedInAs(CELINA);
        reportService.resolve(reportId, null);
        signedInAs(ALA);
        reportService.report(BARTEK, ReportReason.HARASSMENT);
        verify(mailQueue, times(2)).enqueue(any());
    }

    @Test
    void eachReportCarriesHowManyPlayersReportedTheSamePlayer() {
        signedInAs(ALA);
        reportService.report(BARTEK, ReportReason.SPAM);
        signedInAs(CELINA);
        reportService.report(BARTEK, ReportReason.IMPERSONATION);

        assertThat(ours(reportService.recent(ReportStatus.ALL, 100)))
                .extracting(ReportView::reportsAgainstPlayer)
                .containsExactly(2L, 2L);
    }

    @Test
    void aPlayerReportsAtMostTenOthersADay() {
        for (int hoursAgo = 1; hoursAgo <= ReportService.DAILY_REPORTS; hoursAgo++) {
            UUID someone = UUID.randomUUID();
            for (String reason : List.of("SPAM", "OTHER")) {
                jdbcTemplate.update("insert into player_reports (id, reporter_id, reported_id, reason, reported_at) "
                        + "values (?, ?, ?, ?, now() - make_interval(hours => ?))",
                        UUID.randomUUID(), ALA, someone, reason, hoursAgo);
            }
        }
        signedInAs(ALA);

        assertThatThrownBy(() -> reportService.report(BARTEK, ReportReason.SPAM))
                .isInstanceOfSatisfying(ReportLimitException.class, e ->
                        assertThat(e.retryAfter()).as("the oldest of the ten leaves the day in about 14 hours")
                                .isBetween(Duration.ofHours(14).minusMinutes(1), Duration.ofHours(14).plusMinutes(1)));

        jdbcTemplate.update("update player_reports set reported_at = now() - interval '25 hours' "
                + "where reporter_id = ? and reported_at < now() - interval '9 hours 30 minutes'", ALA);
        reportService.report(BARTEK, ReportReason.SPAM);
        reportService.report(BARTEK, ReportReason.HARASSMENT);
        assertThat(ours(reportService.recent(ReportStatus.ALL, 100)))
                .filteredOn(report -> report.reportedId().equals(BARTEK)).hasSize(2);
    }

    @Test
    void aPlayerCannotReportThemselvesNorAnAccountThatIsGone() {
        signedInAs(ALA);

        assertThatThrownBy(() -> reportService.report(ALA, ReportReason.OTHER))
                .isInstanceOf(SelfReportException.class);
        assertThatThrownBy(() -> reportService.report(DELETED, ReportReason.OTHER))
                .isInstanceOf(UnknownPlayerException.class);
        assertThatThrownBy(() -> reportService.report(UUID.randomUUID(), ReportReason.OTHER))
                .isInstanceOf(UnknownPlayerException.class);
    }

    @Test
    void forgettingAPlayerRemovesReportsByThemAndAboutThem() {
        signedInAs(ALA);
        reportService.report(BARTEK, ReportReason.SPAM);
        signedInAs(BARTEK);
        reportService.report(CELINA, ReportReason.SPAM);
        signedInAs(CELINA);
        reportService.report(ALA, ReportReason.SPAM);

        assertThat(reportService.forget(BARTEK)).isEqualTo(2);
        assertThat(reportService.forget(BARTEK)).as("a redelivered event finds nothing left").isZero();
        assertThat(ours(reportService.recent(ReportStatus.ALL, 100)))
                .extracting(ReportView::reporterId, ReportView::reportedId)
                .containsExactly(tuple(CELINA, ALA));
    }

    @Test
    void anAdminClosesAReportAndReportingAgainReopensIt() {
        signedInAs(ALA);
        reportService.report(BARTEK, ReportReason.SPAM);
        UUID reportId = ours(reportService.recent(ReportStatus.ALL, 100)).getFirst().id();

        signedInAs(CELINA);
        reportService.resolve(reportId, "  warned by e-mail  ");

        ReportView closed = ours(reportService.recent(ReportStatus.RESOLVED, 500)).getFirst();
        assertThat(closed.resolvedBy()).isEqualTo(CELINA);
        assertThat(closed.resolutionNote()).isEqualTo("warned by e-mail");
        assertThat(ours(reportService.recent(ReportStatus.OPEN, 500))).isEmpty();

        signedInAs(ALA);
        reportService.report(BARTEK, ReportReason.SPAM);
        ReportView reopened = ours(reportService.recent(ReportStatus.OPEN, 500)).getFirst();
        assertThat(reopened.id()).isEqualTo(reportId);
        assertThat(reopened.resolvedAt()).isNull();
        assertThat(reopened.resolutionNote()).isNull();

        reportService.resolve(reportId, null);
        reportService.reopen(reportId);
        assertThat(ours(reportService.recent(ReportStatus.OPEN, 500))).hasSize(1);
        assertThatThrownBy(() -> reportService.resolve(UUID.randomUUID(), null))
                .isInstanceOf(ReportNotFoundException.class);
    }

    private static List<ReportView> ours(List<ReportView> reports) {
        return reports.stream().filter(report -> report.reporterId().toString().startsWith("40de")).toList();
    }

    private void signedInAs(UUID userId) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(userId.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
}
