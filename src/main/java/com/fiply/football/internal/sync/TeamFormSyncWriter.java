package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.domain.TeamFormMatch;
import com.fiply.football.internal.domain.TeamFormMatchRepository;
import com.fiply.football.internal.domain.TeamFormSync;
import com.fiply.football.internal.domain.TeamFormSyncRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
@RequiredArgsConstructor
class TeamFormSyncWriter {

    private final TeamFormSyncRepository syncRepository;
    private final TeamFormMatchRepository matchRepository;

    @Transactional
    public int replaceMatches(long teamApiId, List<FixtureDto> matches, OffsetDateTime syncedAt) {
        TeamFormSync sync = syncRepository.findByTeamApiId(teamApiId)
                .orElseGet(() -> syncRepository.save(TeamFormSync.of(teamApiId, syncedAt)));
        matchRepository.deleteBySync(sync);
        Set<Long> seen = new HashSet<>();
        List<TeamFormMatch> kept = matches.stream()
                .filter(dto -> counts(dto, teamApiId))
                .filter(dto -> seen.add(dto.fixture().id()))
                .map(dto -> toMatch(sync, dto))
                .toList();
        matchRepository.saveAll(kept);
        sync.markSynced(syncedAt);
        return kept.size();
    }

    static boolean counts(FixtureDto dto, long teamApiId) {
        return ProviderMatches.finishedCompetitive(dto)
                && dto.teams().home().name() != null && dto.teams().away().name() != null
                && (dto.teams().home().id() == teamApiId || dto.teams().away().id() == teamApiId);
    }

    private static TeamFormMatch toMatch(TeamFormSync sync, FixtureDto dto) {
        return TeamFormMatch.of(
                sync,
                dto.fixture().id(),
                dto.fixture().date(),
                dto.league().id(),
                dto.league().name(),
                dto.league().logo(),
                toTeam(dto.teams().home()),
                toTeam(dto.teams().away()),
                dto.goals() != null ? dto.goals().home() : null,
                dto.goals() != null ? dto.goals().away() : null);
    }

    private static TeamFormMatch.ProviderTeam toTeam(FixtureDto.Team team) {
        return new TeamFormMatch.ProviderTeam(team.id(), team.name(), team.logo());
    }
}
