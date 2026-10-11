package com.fiply.football.internal.mapper;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.common.GoalsDto;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureSide;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.Team;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class FixtureMapper {

    public Fixture toEntity(FixtureDto dto, Season season, Team homeTeam, Team awayTeam) {
        Fixture fixture = Fixture.fromApi(
                dto.fixture().id(),
                season,
                homeTeam,
                awayTeam,
                dto.fixture().date(),
                dto.league() != null ? dto.league().round() : null
        );
        update(fixture, dto);
        return fixture;
    }

    public void update(Fixture fixture, FixtureDto dto) {
        String shortStatus = dto.fixture().status().shortStatus();
        FixtureStatus incoming = FixtureStatus.parse(shortStatus).orElse(null);
        if (incoming == null) {
            log.warn("Fixture apiId={} reported unknown status code \"{}\", leaving it at {}",
                    fixture.getApiId(), shortStatus, fixture.getStatus());
            return;
        }
        if (fixture.finishAnnounced() && !incoming.isSettled()) {
            log.warn("Fixture apiId={} regressed from {} to {} after its result was announced, payload ignored",
                    fixture.getApiId(), fixture.getStatus(), incoming);
            return;
        }
        if (fixture.getStatus() == FixtureStatus.CANCELLED && incoming == FixtureStatus.ABANDONED) {
            incoming = FixtureStatus.CANCELLED;
        }
        GoalsDto fulltime = dto.score() != null ? dto.score().fulltime() : null;
        GoalsDto penalty = dto.score() != null ? dto.score().penalty() : null;
        fixture.updateFromApi(
                dto.fixture().date(),
                dto.league() != null ? dto.league().round() : null,
                shortStatus,
                incoming,
                dto.fixture().status().elapsed(),
                dto.goals() != null ? dto.goals().home() : null,
                dto.goals() != null ? dto.goals().away() : null,
                fulltime != null ? fulltime.home() : null,
                fulltime != null ? fulltime.away() : null,
                penalty != null ? penalty.home() : null,
                penalty != null ? penalty.away() : null,
                winnerSide(dto)
        );
        fixture.recordAddedTime(incoming == FixtureStatus.LIVE ? dto.fixture().status().extra() : null);
    }

    private static FixtureSide winnerSide(FixtureDto dto) {
        if (dto.teams() == null) {
            return null;
        }
        if (wins(dto.teams().home())) {
            return FixtureSide.HOME;
        }
        if (wins(dto.teams().away())) {
            return FixtureSide.AWAY;
        }
        return null;
    }

    private static boolean wins(FixtureDto.Team team) {
        return team != null && Boolean.TRUE.equals(team.winner());
    }
}
