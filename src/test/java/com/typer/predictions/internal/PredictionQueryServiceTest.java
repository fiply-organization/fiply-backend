package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.CurrentUserPort;
import com.typer.predictions.internal.port.FixturePort;
import com.typer.predictions.internal.port.GroupContextPort;
import com.typer.shared.game.CardsBucket;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PredictionQueryServiceTest {

    private static final long FIXTURE = 555L;
    private static final long LEAGUE = 1001L;
    private static final UUID USER_ID = UUID.randomUUID();
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-07-06T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW.toInstant(), ZoneOffset.UTC);

    @Mock
    UserPredictionRepository repository;

    @Mock
    FixturePort fixturePort;

    @Mock
    GroupContextPort groupContextPort;

    @Mock
    CurrentUserPort currentUserPort;

    private PredictionQueryService service() {
        return new PredictionQueryService(repository, fixturePort, groupContextPort, currentUserPort, new PredictionLock(CLOCK), CLOCK);
    }

    @Test
    void myPrediction_returnsBetsGroupsAndUnlockedBeforeKickoff() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(new FixturePort.FixtureView(FIXTURE, LEAGUE, NOW.plusHours(2), true)));
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findByUserIdAndFixtureApiId(USER_ID, FIXTURE)).thenReturn(List.of(
                UserPrediction.exactScore(USER_ID, FIXTURE, 2, 1),
                UserPrediction.scorer(USER_ID, FIXTURE, 4003L),
                UserPrediction.cards(USER_ID, FIXTURE, CardsBucket.UNDER_3)
        ));
        UUID groupId = UUID.randomUUID();
        when(groupContextPort.groupsForFixture(USER_ID, LEAGUE))
                .thenReturn(List.of(new GroupContextPort.GroupRef(groupId, "Ekipa z pracy")));

        MyPrediction result = service().myPrediction(FIXTURE);

        assertThat(result.locked()).isFalse();
        assertThat(result.exactScore()).isEqualTo(new MyPrediction.ExactScoreView(2, 1));
        assertThat(result.scorerPlayerId()).isEqualTo(4003L);
        assertThat(result.assistPlayerId()).isNull();
        assertThat(result.cardsBucket()).isEqualTo(CardsBucket.UNDER_3);
        assertThat(result.groups()).containsExactly(new GroupContextPort.GroupRef(groupId, "Ekipa z pracy"));
    }

    @Test
    void myPrediction_lockedAfterKickoff() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(new FixturePort.FixtureView(FIXTURE, LEAGUE, NOW.minusMinutes(1), true)));
        when(currentUserPort.currentUserId()).thenReturn(USER_ID);
        when(repository.findByUserIdAndFixtureApiId(USER_ID, FIXTURE)).thenReturn(List.of());
        when(groupContextPort.groupsForFixture(USER_ID, LEAGUE)).thenReturn(List.of());

        MyPrediction result = service().myPrediction(FIXTURE);

        assertThat(result.locked()).isTrue();
        assertThat(result.exactScore()).isNull();
    }

    @Test
    void myPrediction_unknownFixture_throwsNotFound() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().myPrediction(FIXTURE))
                .isInstanceOf(FixtureNotFoundException.class);
    }
}
