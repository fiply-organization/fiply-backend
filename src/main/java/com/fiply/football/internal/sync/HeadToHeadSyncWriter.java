package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.domain.HeadToHeadMatch;
import com.fiply.football.internal.domain.HeadToHeadPair;
import com.fiply.football.internal.domain.HeadToHeadPairRepository;
import com.fiply.football.internal.domain.HeadToHeadRepository;
import com.fiply.football.internal.domain.TeamPair;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

@Component
@RequiredArgsConstructor
class HeadToHeadSyncWriter {

    private static final String FRIENDLY_MARKER = "friendl";

    private final HeadToHeadPairRepository pairRepository;
    private final HeadToHeadRepository matchRepository;

    @Transactional
    public int replaceMeetings(TeamPair teams, List<FixtureDto> meetings, OffsetDateTime syncedAt) {
        HeadToHeadPair pair = pairRepository.findByTeams(teams)
                .orElseGet(() -> pairRepository.save(HeadToHeadPair.of(teams, syncedAt)));
        matchRepository.deleteByPair(pair);
        Set<Long> seen = new HashSet<>();
        List<HeadToHeadMatch> kept = meetings.stream()
                .filter(dto -> counts(dto, teams))
                .filter(dto -> seen.add(dto.fixture().id()))
                .map(dto -> toMatch(pair, dto))
                .toList();
        matchRepository.saveAll(kept);
        pair.markSynced(syncedAt);
        return kept.size();
    }

    static boolean counts(FixtureDto dto, TeamPair teams) {
        if (dto.fixture() == null || dto.fixture().id() == null || dto.fixture().date() == null
                || dto.fixture().status() == null) {
            return false;
        }
        if (FixtureStatus.parse(dto.fixture().status().shortStatus()).orElse(null) != FixtureStatus.FINISHED) {
            return false;
        }
        if (dto.league() == null || dto.league().id() == null || dto.league().name() == null
                || dto.league().name().toLowerCase(Locale.ROOT).contains(FRIENDLY_MARKER)) {
            return false;
        }
        if (dto.teams() == null || dto.teams().home() == null || dto.teams().away() == null) {
            return false;
        }
        Long home = dto.teams().home().id();
        Long away = dto.teams().away().id();
        return home != null && away != null && !Objects.equals(home, away)
                && TeamPair.of(home, away).equals(teams);
    }

    private static HeadToHeadMatch toMatch(HeadToHeadPair pair, FixtureDto dto) {
        return HeadToHeadMatch.of(
                pair,
                dto.fixture().id(),
                dto.fixture().date(),
                dto.league().id(),
                dto.league().name(),
                dto.league().logo(),
                dto.teams().home().id(),
                dto.teams().away().id(),
                dto.goals() != null ? dto.goals().home() : null,
                dto.goals() != null ? dto.goals().away() : null);
    }
}
