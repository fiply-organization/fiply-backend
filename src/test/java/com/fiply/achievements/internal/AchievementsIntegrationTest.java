package com.fiply.achievements.internal;

import com.fiply.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Sql("/db/profile-stats-seed.sql")
class AchievementsIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("97e00000-0000-0000-0000-000000000001");

    @Autowired
    AchievementService achievementService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("update users set status = 'ACTIVE' where id = ?", PLAYER);
        jdbcTemplate.update("delete from user_achievements where user_id = ?", PLAYER);
    }

    private List<String> storedCodes() {
        return jdbcTemplate.queryForList(
                "select code from user_achievements where user_id = ? order by code", String.class, PLAYER);
    }

    @Test
    void aSettlementUnlocksWhatTheRecordHasAlreadyEarned() {
        achievementService.unlockEarned(PLAYER);

        assertThat(storedCodes())
                .as("five settled bets, one exact score and one season market, so the three first-time badges")
                .containsExactlyInAnyOrder("FIRST_BET_SETTLED", "FIRST_EXACT_SCORE", "FIRST_SEASON_MARKET");
    }

    @Test
    void theSameSettlementArrivingTwiceLeavesOneRowPerBadge() {
        achievementService.unlockEarned(PLAYER);
        achievementService.unlockEarned(PLAYER);

        assertThat(storedCodes()).hasSize(3);
    }

    @Test
    void theProfileSeesEveryBadgeWithHowFarAlongItIs() {
        achievementService.unlockEarned(PLAYER);

        List<AchievementView> views = achievementService.of(PLAYER);

        assertThat(views).hasSize(Achievement.values().length);
        assertThat(views).filteredOn(view -> view.code() == Achievement.TEN_BETS_SETTLED)
                .singleElement()
                .satisfies(view -> {
                    assertThat(view.unlocked()).isFalse();
                    assertThat(view.progress()).isEqualTo(5);
                    assertThat(view.target()).isEqualTo(10);
                });
        assertThat(views).filteredOn(AchievementView::unlocked)
                .allSatisfy(view -> assertThat(view.unlockedAt()).isNotNull());
    }

    @Test
    void aDeletedAccountKeepsNoBadges() {
        achievementService.unlockEarned(PLAYER);

        achievementService.forget(PLAYER);

        assertThat(storedCodes()).isEmpty();
    }

    @Test
    void aBetSettledAfterTheAccountWasDeletedDoesNotBringTheBadgesBack() {
        achievementService.unlockEarned(PLAYER);
        jdbcTemplate.update("update users set status = 'DELETED' where id = ?", PLAYER);
        achievementService.forget(PLAYER);

        achievementService.unlockEarned(PLAYER);

        assertThat(storedCodes()).isEmpty();
    }
}
