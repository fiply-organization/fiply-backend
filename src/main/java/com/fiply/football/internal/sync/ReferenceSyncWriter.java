package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.league.LeagueDto;
import com.fiply.football.internal.client.dto.league.SeasonDto;
import com.fiply.football.internal.client.dto.player.SquadDto;
import com.fiply.football.internal.client.dto.team.TeamDto;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.LeagueRepository;
import com.fiply.football.internal.domain.Player;
import com.fiply.football.internal.domain.PlayerRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.domain.SquadMember;
import com.fiply.football.internal.domain.SquadMemberRepository;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamRepository;
import com.fiply.football.internal.mapper.LeagueMapper;
import com.fiply.football.internal.mapper.PlayerMapper;
import com.fiply.football.internal.mapper.SeasonMapper;
import com.fiply.football.internal.mapper.TeamMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
class ReferenceSyncWriter {

    private final LeagueRepository leagueRepository;
    private final SeasonRepository seasonRepository;
    private final TeamRepository teamRepository;
    private final PlayerRepository playerRepository;
    private final SquadMemberRepository squadMemberRepository;
    private final LeagueMapper leagueMapper;
    private final SeasonMapper seasonMapper;
    private final TeamMapper teamMapper;
    private final PlayerMapper playerMapper;

    @Transactional
    public void upsertLeagueWithSeasons(LeagueDto dto) {
        League league = leagueRepository.findByApiId(dto.league().id())
                .map(existing -> {
                    leagueMapper.update(existing, dto);
                    return existing;
                })
                .orElseGet(() -> leagueRepository.save(leagueMapper.toEntity(dto)));
        List<SeasonDto> seasons = dto.seasons() != null ? dto.seasons() : List.of();
        for (SeasonDto seasonDto : seasons) {
            if (seasonDto.year() == null) {
                continue;
            }
            Season season = seasonRepository.findByLeagueAndYear(league, seasonDto.year())
                    .map(existing -> {
                        seasonMapper.update(existing, seasonDto);
                        return existing;
                    })
                    .orElseGet(() -> seasonRepository.save(seasonMapper.toEntity(league, seasonDto)));
            if (season.isCurrent()) {
                reportCoverageGaps(league, season);
            }
        }
    }

    private void reportCoverageGaps(League league, Season season) {
        List<String> missing = new ArrayList<>();
        if (!season.isCoversLineups()) {
            missing.add("line-ups");
        }
        if (!season.isCoversFixtureStatistics()) {
            missing.add("fixture statistics");
        }
        if (!season.isCoversPlayers()) {
            missing.add("player statistics");
        }
        if (!season.isCoversStandings()) {
            missing.add("standings");
        }
        if (!season.isCoversPredictions()) {
            missing.add("predictions");
        }
        if (missing.isEmpty()) {
            return;
        }
        log.warn("API-Football declares no coverage of [{}] for league apiId={} season={} — those syncs are skipped "
                        + "until the provider says otherwise",
                String.join(", ", missing), league.getApiId(), season.getYear());
    }

    @Transactional
    public void upsertTeams(List<TeamDto> dtos) {
        for (TeamDto dto : dtos) {
            if (dto.team() == null || dto.team().id() == null) {
                continue;
            }
            teamRepository.findByApiId(dto.team().id())
                    .ifPresentOrElse(
                            existing -> teamMapper.update(existing, dto),
                            () -> teamRepository.save(teamMapper.toEntity(dto))
                    );
        }
    }

    @Transactional
    public void upsertSquad(SquadDto dto) {
        if (dto.team() == null || dto.team().id() == null) {
            return;
        }
        Team team = teamRepository.findByApiId(dto.team().id()).orElse(null);
        if (team == null) {
            log.warn("Skipping squad sync for unknown team apiId={}", dto.team().id());
            return;
        }
        List<SquadDto.SquadPlayer> players = dto.players() == null ? List.of() : dto.players().stream()
                .filter(playerDto -> playerDto.id() != null)
                .toList();
        if (players.isEmpty()) {
            return;
        }
        squadMemberRepository.deleteByTeamExcept(team, players.stream().map(SquadDto.SquadPlayer::id).toList());
        Map<Long, SquadMember> members = squadMemberRepository.findWithPlayersByTeam(team).stream()
                .collect(Collectors.toMap(member -> member.getPlayer().getApiId(), Function.identity(),
                        (first, second) -> first, HashMap::new));
        for (SquadDto.SquadPlayer playerDto : players) {
            Player player = playerRepository.findByApiId(playerDto.id())
                    .map(existing -> {
                        playerMapper.update(existing, playerDto, team);
                        return existing;
                    })
                    .orElseGet(() -> playerRepository.save(playerMapper.toEntity(playerDto, team)));
            SquadMember member = members.get(playerDto.id());
            if (member == null) {
                members.put(playerDto.id(), squadMemberRepository.save(SquadMember.of(team, player, playerDto.number())));
            } else {
                member.renumber(playerDto.number());
            }
        }
    }
}
