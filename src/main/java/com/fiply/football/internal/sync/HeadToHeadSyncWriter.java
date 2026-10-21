package com.fiply.football.internal.sync;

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
import java.util.Set;

@Component
@RequiredArgsConstructor
class HeadToHeadSyncWriter {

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
        return ProviderMatches.finishedCompetitive(dto)
                && TeamPair.of(dto.teams().home().id(), dto.teams().away().id()).equals(teams);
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
