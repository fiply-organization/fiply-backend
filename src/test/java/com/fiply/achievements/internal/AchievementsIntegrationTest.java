package com.fiply.achievements.internal;

import com.fiply.IntegrationTest;
import com.fiply.achievements.internal.domain.PlayerAchievementLevelRepository;
import com.fiply.achievements.internal.port.PlayerRecordPort;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
class AchievementsIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("97e00000-0000-0000-0000-0000000000c1");
    private static final Instant NOW = Instant.parse("2027-02-01T12:00:00Z");
    private static final long FIRST_FIXTURE = 979001;

    @Autowired
    PlayerAchievementLevelRepository repository;

    @Autowired
    PlayerRecordPort playerRecordPort;

    @Autowired
    AchievementProperties shippedProperties;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    TransactionTemplate transaction;

    @BeforeEach
    void createPlayer() {
        jdbcTemplate.update("""
                insert into users (id, login, email, role, status, points, created_at, updated_at)
                values (?, 'achievementplayer', 'achievementplayer@example.com', 'USER', 'ACTIVE', 0, now(), now())
                """, PLAYER);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from player_achievement_levels where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from user_achievements where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from user_predictions where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from users where id = ?", PLAYER);
    }

    private AchievementService service(Integer... scorerThresholds) {
        Map<AchievementKey, List<Integer>> thresholds = new EnumMap<>(AchievementKey.class);
        for (AchievementKey key : AchievementKey.values()) {
            thresholds.put(key, List.of(1, 3));
        }
        if (scorerThresholds.length > 0) {
            thresholds.put(AchievementKey.SCORERS, List.of(scorerThresholds));
        }
        return new AchievementService(repository, playerRecordPort, () -> PLAYER,
                new AchievementProperties(thresholds), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private void award(AchievementService service) {
        transaction.executeWithoutResult(status -> service.awardEarned(PLAYER));
    }

    private AchievementView mine(AchievementService service, AchievementKey key) {
        return transaction.execute(status -> service.mine()).achievements().stream()
                .filter(achievement -> achievement.key() == key)
                .findFirst().orElseThrow();
    }

    private void bet(long fixture, String type, Integer player, String result, String outcome) {
        boolean score = type.equals("EXACT_SCORE");
        jdbcTemplate.update("""
                insert into user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, bet_type,
                                              predicted_home_goals, predicted_away_goals, predicted_player_api_id,
                                              predicted_cards_bucket, result, outcome, global_points, max_points,
                                              created_at, updated_at, kickoff_at)
                values (gen_random_uuid(), ?, 'MATCH', ?, 1, ?, ?, ?, ?, ?, ?, ?, 0, 4, now(), now(), now())
                """, PLAYER, fixture, type, score ? 1 : null, score ? 0 : null, player,
                type.equals("CARDS") ? "NONE" : null, result, outcome);
    }

    private void scorersHit(int count) {
        for (int index = 0; index < count; index++) {
            bet(FIRST_FIXTURE + index, "SCORER", 940001, "WON", "HIT");
        }
    }

    @Test
    void everyCounterTakesOnlyItsOwnHits() {
        bet(FIRST_FIXTURE, "SCORER", 940001, "WON", "HIT");
        bet(FIRST_FIXTURE, "ASSIST", 940002, "WON", "HIT");
        bet(FIRST_FIXTURE, "CARDS", null, "WON", "HIT");
        bet(FIRST_FIXTURE, "EXACT_SCORE", null, "WON", "EXACT_HIT");
        bet(FIRST_FIXTURE + 1, "SCORER", null, "WON", "HIT");
        bet(FIRST_FIXTURE + 1, "ASSIST", null, "WON", "HIT");
        bet(FIRST_FIXTURE + 1, "EXACT_SCORE", null, "WON", "WINNER_HIT");
        bet(FIRST_FIXTURE + 2, "SCORER", 940001, "LOST", "MISS");
        bet(FIRST_FIXTURE + 3, "SCORER", 940001, "VOID", "VOID");
        bet(FIRST_FIXTURE + 4, "SCORER", 940001, "PENDING", null);

        assertThat(playerRecordPort.of(PLAYER))
                .as("nobody picks are no hit players, and only won or lost bets make a match count")
                .isEqualTo(new PlayerRecord(1, 1, 1, 1, 3));
    }

    @Test
    void aNewPlayerSeesEveryAchievementAtLevelZero() {
        AchievementsView view = transaction.execute(status -> service().mine());

        assertThat(view.achievements()).extracting(AchievementView::key).containsExactly(AchievementKey.values());
        assertThat(view.achievements()).allSatisfy(achievement -> {
            assertThat(achievement.progress()).isZero();
            assertThat(achievement.level()).isZero();
            assertThat(achievement.seenLevel()).isZero();
            assertThat(achievement.levels()).extracting(AchievementLevel::earnedAt).containsOnlyNulls();
        });
        assertThat(mine(service(), AchievementKey.SCORERS).sport()).isEqualTo("football");
        assertThat(mine(service(), AchievementKey.MATCHES).sport()).isNull();
    }

    @Test
    void levelsReachedBeforeTheDeploymentAreAwardedOnTheFirstRead() {
        scorersHit(4);

        AchievementView scorers = mine(service(), AchievementKey.SCORERS);

        assertThat(scorers.progress()).as("the count is not capped at the last threshold").isEqualTo(4);
        assertThat(scorers.level()).isEqualTo(2);
        assertThat(scorers.seenLevel()).isZero();
        assertThat(scorers.levels()).containsExactly(
                new AchievementLevel(1, NOW.atOffset(ZoneOffset.UTC)),
                new AchievementLevel(3, NOW.atOffset(ZoneOffset.UTC)));
    }

    @Test
    void aSettlementDeliveredTwiceLeavesOneRowPerLevel() {
        scorersHit(3);

        award(service());
        award(service());

        assertThat(jdbcTemplate.queryForList("select level from player_achievement_levels where user_id = ? "
                + "and achievement_key = 'SCORERS' order by level", Integer.class, PLAYER)).containsExactly(1, 2);
    }

    @Test
    void aCorrectionOrAHigherThresholdDoesNotTakeALevelBack() {
        scorersHit(3);
        award(service());
        jdbcTemplate.update("update user_predictions set result = 'LOST', outcome = 'MISS' "
                + "where user_id = ? and fixture_api_id = ?", PLAYER, FIRST_FIXTURE);
        award(service());

        AchievementView corrected = mine(service(), AchievementKey.SCORERS);
        assertThat(corrected.progress()).isEqualTo(2);
        assertThat(corrected.level()).isEqualTo(2);
        assertThat(mine(service(10, 20, 30), AchievementKey.SCORERS).level()).isEqualTo(2);
    }

    @Test
    void seenNeverGoesAboveTheEarnedLevelNorDown() {
        scorersHit(1);
        award(service());

        transaction.executeWithoutResult(status -> service().markSeen(List.of(
                new AchievementSeen("SCORERS", 2), new AchievementSeen("NOT_KNOWN_YET", 1))));
        assertThat(mine(service(), AchievementKey.SCORERS).seenLevel()).isEqualTo(1);
        assertThat(mine(service(), AchievementKey.MATCHES).seenLevel()).isZero();

        bet(FIRST_FIXTURE + 1, "SCORER", 940001, "WON", "HIT");
        bet(FIRST_FIXTURE + 2, "SCORER", 940001, "WON", "HIT");
        AchievementView next = mine(service(), AchievementKey.SCORERS);
        assertThat(next.level()).isEqualTo(2);
        assertThat(next.seenLevel()).isEqualTo(1);

        transaction.executeWithoutResult(status -> service().markSeen(List.of(new AchievementSeen("SCORERS", 2))));
        transaction.executeWithoutResult(status -> service().markSeen(List.of(new AchievementSeen("SCORERS", 1))));
        assertThat(mine(service(), AchievementKey.SCORERS).seenLevel()).isEqualTo(2);
    }

    @Test
    void anotherPlayerSeesOnlyEarnedLevels() {
        bet(FIRST_FIXTURE, "SCORER", 940001, "WON", "HIT");
        bet(FIRST_FIXTURE, "CARDS", null, "LOST", "MISS");

        PlayerAchievementsView view = transaction.execute(status -> service().of(PLAYER));

        assertThat(view.achievements()).extracting(PlayerAchievementsView.PlayerAchievement::key)
                .containsExactly(AchievementKey.SCORERS, AchievementKey.MATCHES);
        assertThat(view.achievements().getFirst().level()).isEqualTo(1);
        assertThat(view.achievements().getFirst().levels()).singleElement().satisfies(level -> {
            assertThat(level.threshold()).isEqualTo(1);
            assertThat(level.earnedAt()).isEqualTo(NOW.atOffset(ZoneOffset.UTC));
        });
    }

    @Test
    void aDeletedAccountIsNotVisibleAndDoesNotGetItsLevelsBack() {
        scorersHit(3);
        award(service());
        jdbcTemplate.update("insert into user_achievements (id, user_id, code, unlocked_at) "
                + "values (gen_random_uuid(), ?, 'FIRST_BET_SETTLED', now())", PLAYER);
        jdbcTemplate.update("update users set status = 'DELETED' where id = ?", PLAYER);
        transaction.executeWithoutResult(status -> service().forget(PLAYER));

        award(service());

        assertThat(repository.findByUserIdOrderByLevel(PLAYER)).isEmpty();
        assertThat(jdbcTemplate.queryForObject("select count(*) from user_achievements where user_id = ?",
                Long.class, PLAYER)).isZero();
        assertThatThrownBy(() -> transaction.execute(status -> service().of(PLAYER)))
                .isInstanceOf(PlayerNotVisibleException.class);
    }

    @Test
    void theApplicationShipsTheAgreedThresholds() {
        assertThat(shippedProperties.of(AchievementKey.SCORERS)).containsExactly(10, 30, 75, 140, 210, 320, 450);
        assertThat(shippedProperties.of(AchievementKey.EXACT_SCORES)).containsExactly(3, 10, 20, 40, 60, 90, 150);
        assertThat(shippedProperties.of(AchievementKey.ASSISTS)).containsExactly(4, 12, 30, 60, 90, 140, 200);
        assertThat(shippedProperties.of(AchievementKey.CARDS)).containsExactly(10, 40, 90, 170, 260, 400, 550);
        assertThat(shippedProperties.of(AchievementKey.MATCHES))
                .containsExactly(25, 100, 200, 400, 600, 900, 1500);
    }
}
