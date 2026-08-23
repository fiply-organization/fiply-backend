package com.typer.predictions.internal;

import com.typer.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "football.sync.enabled=false")
@Import(TestcontainersConfiguration.class)
@Sql("/db/ranking-seed.sql")
class MatchRankingIntegrationTest {

    private static final long FIXTURE = 920001L;
    private static final UUID KAROL = UUID.fromString("93e00000-0000-0000-0000-000000000001");
    private static final UUID PATRYK = UUID.fromString("93e00000-0000-0000-0000-000000000002");
    private static final UUID STRANGER = UUID.fromString("93e00000-0000-0000-0000-000000000003");

    @Autowired
    MatchRankingService rankingService;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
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

    @Test
    void listsGroupMatesOrderedByPointsAndResolvesTheirProfiles() {
        signedInAs(KAROL);

        MatchRanking ranking = rankingService.ranking(FIXTURE, null, null);

        assertThat(ranking.locked()).isTrue();
        assertThat(ranking.rows()).hasSize(2);

        MatchRanking.Row leader = ranking.rows().getFirst();
        assertThat(leader.userId()).isEqualTo(PATRYK);
        assertThat(leader.login()).isEqualTo("patryk");
        assertThat(leader.avatar()).isEqualTo("patryk.png");
        assertThat(leader.points()).isEqualTo(4);
        assertThat(leader.betsPlaced()).isEqualTo(2);
        assertThat(leader.betsTotal()).isEqualTo(4);
        assertThat(leader.rank()).isEqualTo(1);
        assertThat(leader.me()).isFalse();

        MatchRanking.Row mine = ranking.rows().get(1);
        assertThat(mine.userId()).isEqualTo(KAROL);
        assertThat(mine.points()).isZero();
        assertThat(mine.me()).isTrue();
    }

    @Test
    void someoneFromAnotherGroupNeverShowsUp() {
        signedInAs(KAROL);

        assertThat(rankingService.ranking(FIXTURE, null, null).rows())
                .extracting(MatchRanking.Row::userId)
                .doesNotContain(STRANGER);
    }

    @Test
    void theStrangerSeesOnlyHimself() {
        signedInAs(STRANGER);

        assertThat(rankingService.ranking(FIXTURE, null, null).rows())
                .extracting(MatchRanking.Row::userId)
                .containsExactly(STRANGER);
    }
}
