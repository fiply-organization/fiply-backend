package com.fiply.achievements.internal;

import com.fiply.IntegrationTest;
import com.fiply.achievements.internal.BadgeProperties.Challenge;
import com.fiply.achievements.internal.domain.PlayerBadgeRepository;
import com.fiply.achievements.internal.port.PlayerRecordPort;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
class BadgesIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("97e00000-0000-0000-0000-0000000000b1");
    private static final Instant MID_JANUARY = Instant.parse("2027-01-15T12:00:00Z");
    private static final Instant FEBRUARY = Instant.parse("2027-01-31T23:00:00Z");
    private static final Instant MID_FEBRUARY = Instant.parse("2027-02-15T12:00:00Z");
    private static final long FIRST_FIXTURE = 978001;

    private final List<Object> published = new ArrayList<>();

    @Autowired
    PlayerBadgeRepository repository;

    @Autowired
    PlayerRecordPort playerRecordPort;

    @Autowired
    BadgeProperties shippedProperties;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    TransactionTemplate transaction;

    @BeforeEach
    void createPlayer() {
        jdbcTemplate.update("""
                insert into users (id, login, email, role, status, points, created_at, updated_at)
                values (?, 'badgeplayer', 'badgeplayer@example.com', 'USER', 'ACTIVE', 0, now(), now())
                """, PLAYER);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from player_badges where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from user_predictions where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from users where id = ?", PLAYER);
    }

    private BadgeService at(Instant now) {
        BadgeProperties properties = new BadgeProperties(List.of(
                new Challenge(YearMonth.of(2027, 1), BadgeChallengeType.MATCHES_WITH_POINTS, 2),
                new Challenge(YearMonth.of(2027, 2), BadgeChallengeType.MATCHES_WITH_POINTS, 3)));
        return new BadgeService(repository, playerRecordPort, () -> PLAYER, properties, published::add,
                Clock.fixed(now, ZoneOffset.UTC), "Europe/Warsaw");
    }

    private void award(Instant now) {
        transaction.executeWithoutResult(status -> at(now).awardEarned(PLAYER));
    }

    private BadgesView viewAt(Instant now) {
        return transaction.execute(status -> at(now).mine());
    }

    private void bet(long fixture, String type, String kickoff, String result, String outcome, int points) {
        jdbcTemplate.update("""
                insert into user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, bet_type,
                                              predicted_home_goals, predicted_away_goals, predicted_player_api_id,
                                              result, outcome, global_points, max_points, created_at, updated_at,
                                              kickoff_at)
                values (gen_random_uuid(), ?, 'MATCH', ?, 1, ?, ?, ?, ?, ?, ?, ?, 4, now(), now(), ?::timestamptz)
                """, PLAYER, fixture, type,
                type.equals("EXACT_SCORE") ? 1 : null, type.equals("EXACT_SCORE") ? 0 : null,
                type.equals("EXACT_SCORE") ? null : 940001, result, outcome, points, kickoff);
    }

    private void scorerBet(long fixture, String kickoff, Integer player, String result, String outcome, int points) {
        bet(fixture, "SCORER", kickoff, result, outcome, points);
        jdbcTemplate.update("update user_predictions set predicted_player_api_id = ? "
                + "where user_id = ? and fixture_api_id = ? and bet_type = 'SCORER'", player, PLAYER, fixture);
    }

    private BadgeService scorersIn(Instant now, int target) {
        BadgeProperties properties = new BadgeProperties(List.of(
                new Challenge(YearMonth.of(2027, 2), BadgeChallengeType.SCORERS_HIT, target)));
        return new BadgeService(repository, playerRecordPort, () -> PLAYER, properties, published::add,
                Clock.fixed(now, ZoneOffset.UTC), "Europe/Warsaw");
    }

    private void scored(long fixture, String kickoff) {
        bet(fixture, "EXACT_SCORE", kickoff, "WON", "WINNER_HIT", 2);
    }

    @Test
    void aMatchCountsOnceAndOnlyWithPoints() {
        scored(FIRST_FIXTURE, "2027-01-02T15:00:00Z");
        bet(FIRST_FIXTURE, "SCORER", "2027-01-02T15:00:00Z", "WON", "HIT", 2);
        bet(FIRST_FIXTURE + 1, "EXACT_SCORE", "2027-01-03T15:00:00Z", "LOST", "MISS", 0);
        bet(FIRST_FIXTURE + 2, "EXACT_SCORE", "2027-01-04T15:00:00Z", "VOID", "VOID", 0);
        award(MID_JANUARY);

        BadgesView view = viewAt(MID_JANUARY);

        assertThat(view.current().key()).isEqualTo("2027-01");
        assertThat(view.current().progress()).isEqualTo(1);
        assertThat(view.current().target()).isEqualTo(2);
        assertThat(view.current().earnedAt()).isNull();
        assertThat(view.current().endsAt()).isEqualTo(OffsetDateTime.parse("2027-02-01T00:00:00+01:00"));
        assertThat(view.earned()).isEmpty();
    }

    @Test
    void theMonthIsCutByKickoffInWarsaw() {
        scored(FIRST_FIXTURE, "2026-12-31T22:59:00Z");
        scored(FIRST_FIXTURE + 1, "2026-12-31T23:00:00Z");
        scored(FIRST_FIXTURE + 2, "2027-01-31T23:00:00Z");

        assertThat(viewAt(MID_JANUARY).current().progress())
                .as("only the match kicking off at Warsaw midnight on 1 January belongs to January")
                .isEqualTo(1);
    }

    @Test
    void aBadgeReachedBeforeTheDeploymentIsAwardedOnTheFirstRead() {
        scored(FIRST_FIXTURE, "2027-01-02T15:00:00Z");
        scored(FIRST_FIXTURE + 1, "2027-01-03T15:00:00Z");
        scored(FIRST_FIXTURE + 2, "2027-01-04T15:00:00Z");

        BadgesView view = viewAt(MID_JANUARY);

        assertThat(view.current().progress()).as("three matches never overfill a bar of two").isEqualTo(2);
        assertThat(view.current().earnedAt()).isEqualTo(MID_JANUARY.atOffset(ZoneOffset.UTC));
        assertThat(view.earned()).singleElement().satisfies(badge -> {
            assertThat(badge.key()).isEqualTo("2027-01");
            assertThat(badge.seen()).isFalse();
        });
    }

    @Test
    void earningABadgeIsAnnouncedOnceAndNeverForOneAlreadyStored() {
        scored(FIRST_FIXTURE, "2027-01-02T15:00:00Z");
        award(MID_JANUARY);
        assertThat(published).as("one match of two is not a badge yet").isEmpty();

        scored(FIRST_FIXTURE + 1, "2027-01-03T15:00:00Z");
        award(MID_JANUARY);
        award(MID_JANUARY.plusSeconds(60));
        viewAt(MID_JANUARY.plusSeconds(120));

        assertThat(published).containsExactly(new BadgeEarned(PLAYER, YearMonth.of(2027, 1)));
    }

    @Test
    void aCorrectionDoesNotTakeAnEarnedBadgeBack() {
        scored(FIRST_FIXTURE, "2027-01-02T15:00:00Z");
        scored(FIRST_FIXTURE + 1, "2027-01-03T15:00:00Z");
        award(MID_JANUARY);
        jdbcTemplate.update("update user_predictions set global_points = 0, result = 'LOST', outcome = 'MISS' "
                + "where user_id = ? and fixture_api_id = ?", PLAYER, FIRST_FIXTURE);
        award(MID_JANUARY.plusSeconds(60));

        BadgesView view = viewAt(MID_JANUARY.plusSeconds(120));

        assertThat(view.current().progress()).isEqualTo(2);
        assertThat(view.earned()).singleElement()
                .satisfies(badge -> assertThat(badge.earnedAt()).isEqualTo(MID_JANUARY.atOffset(ZoneOffset.UTC)));
    }

    @Test
    void aJanuaryMatchSettledInFebruaryStillEarnsJanuary() {
        scored(FIRST_FIXTURE, "2027-01-30T15:00:00Z");
        scored(FIRST_FIXTURE + 1, "2027-01-31T20:00:00Z");
        award(FEBRUARY);

        BadgesView view = viewAt(FEBRUARY);

        assertThat(view.current().key()).isEqualTo("2027-02");
        assertThat(view.current().progress()).isZero();
        assertThat(view.earned()).extracting(BadgesView.EarnedBadge::key).containsExactly("2027-01");
    }

    @Test
    void aMonthWithoutAChallengeHasNoCurrentBadgeAndHidesTheNextOne() {
        BadgesView view = viewAt(Instant.parse("2026-12-31T22:59:59Z"));

        assertThat(view.current()).isNull();
        assertThat(view.earned()).isEmpty();
        assertThat(viewAt(Instant.parse("2026-12-31T23:00:00Z")).current().key()).isEqualTo("2027-01");
    }

    @Test
    void seenIsKeptOnlyForTheKeysSent() {
        scored(FIRST_FIXTURE, "2027-01-02T15:00:00Z");
        scored(FIRST_FIXTURE + 1, "2027-01-03T15:00:00Z");
        award(MID_JANUARY);

        transaction.executeWithoutResult(status -> at(MID_JANUARY).markSeen(List.of("2027-02")));
        assertThat(viewAt(MID_JANUARY).earned()).singleElement()
                .satisfies(badge -> assertThat(badge.seen()).isFalse());

        transaction.executeWithoutResult(status -> at(MID_JANUARY).markSeen(List.of("2027-01")));
        assertThat(viewAt(MID_JANUARY).earned()).singleElement()
                .satisfies(badge -> assertThat(badge.seen()).isTrue());
    }

    @Test
    void aDeletedAccountLosesItsBadgesAndDoesNotGetThemBack() {
        scored(FIRST_FIXTURE, "2027-01-02T15:00:00Z");
        scored(FIRST_FIXTURE + 1, "2027-01-03T15:00:00Z");
        award(MID_JANUARY);
        jdbcTemplate.update("update users set status = 'DELETED' where id = ?", PLAYER);
        transaction.executeWithoutResult(status -> at(MID_JANUARY).forget(PLAYER));

        award(MID_JANUARY);

        assertThat(repository.findByUserIdOrderByBadgeKeyDesc(PLAYER)).isEmpty();
        assertThatThrownBy(() -> at(MID_JANUARY).of(PLAYER)).isInstanceOf(PlayerNotVisibleException.class);
    }

    @Test
    void anotherPlayerSeesOnlyEarnedBadges() {
        scored(FIRST_FIXTURE, "2027-01-02T15:00:00Z");
        assertThat(at(MID_JANUARY).of(PLAYER).earned()).isEmpty();

        scored(FIRST_FIXTURE + 1, "2027-01-03T15:00:00Z");
        award(MID_JANUARY);

        assertThat(at(MID_JANUARY).of(PLAYER).earned()).containsExactly(new PlayerBadgesView.PlayerEarnedBadge(
                "2027-01", "football", BadgeChallengeType.MATCHES_WITH_POINTS, 2,
                MID_JANUARY.atOffset(ZoneOffset.UTC)));
    }

    @Test
    void onlyAHitPlayerCountsForTheScorersChallenge() {
        scorerBet(FIRST_FIXTURE, "2027-01-31T22:59:00Z", 940001, "WON", "HIT", 2);
        scorerBet(FIRST_FIXTURE + 1, "2027-01-31T23:00:00Z", 940001, "WON", "HIT", 2);
        scorerBet(FIRST_FIXTURE + 2, "2027-02-10T15:00:00Z", null, "WON", "HIT", 2);
        scorerBet(FIRST_FIXTURE + 3, "2027-02-11T15:00:00Z", 940001, "LOST", "MISS", 0);
        scorerBet(FIRST_FIXTURE + 4, "2027-02-12T15:00:00Z", 940001, "VOID", "VOID", 0);
        bet(FIRST_FIXTURE + 5, "ASSIST", "2027-02-13T15:00:00Z", "WON", "HIT", 2);
        scored(FIRST_FIXTURE + 6, "2027-02-14T15:00:00Z");
        scorerBet(FIRST_FIXTURE + 7, "2027-02-28T23:00:00Z", 940001, "WON", "HIT", 2);

        BadgesView view = transaction.execute(status -> scorersIn(MID_FEBRUARY, 2).mine());

        assertThat(view.current().type()).isEqualTo(BadgeChallengeType.SCORERS_HIT);
        assertThat(view.current().progress())
                .as("only the player hit at Warsaw midnight on 1 February counts")
                .isEqualTo(1);
        assertThat(view.earned()).isEmpty();
    }

    @Test
    void enoughHitScorersEarnTheBadge() {
        scorerBet(FIRST_FIXTURE, "2027-02-02T15:00:00Z", 940001, "WON", "HIT", 2);
        scorerBet(FIRST_FIXTURE + 1, "2027-02-03T15:00:00Z", 940001, "WON", "HIT", 2);

        transaction.executeWithoutResult(status -> scorersIn(MID_FEBRUARY, 2).awardEarned(PLAYER));

        assertThat(published).containsExactly(new BadgeEarned(PLAYER, YearMonth.of(2027, 2)));
    }

    @Test
    void theApplicationShipsTheJanuaryAndFebruaryChallenges() {
        assertThat(shippedProperties.challenges()).containsExactly(
                new Challenge(YearMonth.of(2027, 1), BadgeChallengeType.MATCHES_WITH_POINTS, 10),
                new Challenge(YearMonth.of(2027, 2), BadgeChallengeType.SCORERS_HIT, 5));
    }
}
