package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.common.LeagueRef;
import com.fiply.football.internal.client.dto.common.TeamRef;
import com.fiply.football.internal.client.dto.player.PlayerStatisticsDto;
import com.fiply.football.internal.domain.FixtureLineupRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.PlayerCleanSheetRow;
import com.fiply.football.internal.domain.Player;
import com.fiply.football.internal.domain.PlayerRepository;
import com.fiply.football.internal.domain.SquadMember;
import com.fiply.football.internal.domain.SquadMemberRepository;
import com.fiply.football.internal.domain.PlayerStatistic;
import com.fiply.football.internal.domain.PlayerStatisticRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlayerStatisticsSyncWriterTest {

    private static final long LEAGUE_API_ID = 1001L;

    @Mock
    PlayerStatisticRepository statisticRepository;

    @Mock
    PlayerRepository playerRepository;

    @Mock
    SquadMemberRepository squadMemberRepository;

    @Mock
    TeamRepository teamRepository;

    @Mock
    FixtureLineupRepository lineupRepository;

    private PlayerStatisticsSyncWriter writer;
    private Season season;
    private Team team;
    private Player player;

    @BeforeEach
    void setUp() {
        writer = new PlayerStatisticsSyncWriter(statisticRepository, playerRepository, squadMemberRepository,
                teamRepository, lineupRepository);
        League league = League.fromApi(LEAGUE_API_ID, "Mock League", "League", null, "Mockland", "MK", null);
        season = Season.fromApi(league, 2026, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"), true);
        team = Team.fromApi(2001L, "Mock United", "MUN", null, null);
        player = Player.fromApi(7001L, "R. Lewandowski", "Attacker", 9, "photo", team);
    }

    private static PlayerStatisticsDto dto(PlayerStatisticsDto.Statistics statistics) {
        return new PlayerStatisticsDto(
                new PlayerStatisticsDto.Player(7001L, "R. Lewandowski", "Robert", "Lewandowski",
                        37, null, "Poland", null, null, false, "photo"),
                statistics == null ? null : List.of(statistics));
    }

    private static PlayerStatisticsDto.Statistics statistics(Integer goals, Integer assists) {
        return new PlayerStatisticsDto.Statistics(
                new TeamRef(2001L, "Mock United", null), null,
                new PlayerStatisticsDto.Statistics.Games(20, 18, 1600, 9, "Attacker", "7.8", false),
                null, null,
                new PlayerStatisticsDto.Statistics.Goals(goals, null, assists, null),
                null, null, null, null, null,
                new PlayerStatisticsDto.Statistics.Cards(4, 0, 1),
                null);
    }

    @Test
    void upsertPlayerStatistics_createsRowFromApiNumbers() {
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(team));
        when(playerRepository.findByApiId(7001L)).thenReturn(Optional.of(player));
        PlayerStatistic created = PlayerStatistic.fromApi(season, team, player);
        when(statisticRepository.findBySeasonAndTeamAndPlayer(season, team, player)).thenReturn(Optional.empty());
        when(statisticRepository.save(any(PlayerStatistic.class))).thenReturn(created);

        writer.upsertPlayerStatistics(LEAGUE_API_ID, season, List.of(dto(statistics(26, 7))));

        assertThat(created.getGoals()).isEqualTo(26);
        assertThat(created.getAssists()).isEqualTo(7);
        assertThat(created.getAppearances()).isEqualTo(20);
        assertThat(created.getMinutes()).isEqualTo(1600);
        assertThat(created.getPosition()).isEqualTo("Attacker");
        assertThat(created.getYellowCards()).isEqualTo(4);
        assertThat(created.getRedCards()).isEqualTo(1);
    }

    @Test
    void upsertPlayerStatistics_provisionsPlayerMissingFromSquadSync() {
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(team));
        when(playerRepository.findByApiId(7001L)).thenReturn(Optional.empty());
        when(playerRepository.save(any(Player.class))).thenReturn(player);
        when(statisticRepository.findBySeasonAndTeamAndPlayer(season, team, player)).thenReturn(Optional.empty());
        when(statisticRepository.save(any(PlayerStatistic.class)))
                .thenReturn(PlayerStatistic.fromApi(season, team, player));

        writer.upsertPlayerStatistics(LEAGUE_API_ID, season, List.of(dto(statistics(3, 1))));

        verify(playerRepository).save(any(Player.class));
        verify(squadMemberRepository).save(any(SquadMember.class));
    }

    @Test
    void upsertPlayerStatistics_aMissingGoalsBlockStaysUnknownRatherThanZero() {
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(team));
        when(playerRepository.findByApiId(7001L)).thenReturn(Optional.of(player));
        PlayerStatistic created = PlayerStatistic.fromApi(season, team, player);
        when(statisticRepository.findBySeasonAndTeamAndPlayer(season, team, player)).thenReturn(Optional.empty());
        when(statisticRepository.save(any(PlayerStatistic.class))).thenReturn(created);

        writer.upsertPlayerStatistics(LEAGUE_API_ID, season, List.of(dto(statistics(null, null))));

        assertThat(created.getGoals())
                .as("a zero here would read on the profile as a measured zero, which is a different claim")
                .isNull();
        assertThat(created.getAssists()).isNull();
    }

    @Test
    void recalculateCleanSheets_countsStartsInMatchesWithoutConcededGoals() {
        PlayerStatistic keeper = PlayerStatistic.fromApi(season, team, player);
        PlayerStatistic other = PlayerStatistic.fromApi(season, team,
                Player.fromApi(7002L, "Kounde", "Defender", 23, "photo", team));
        other.applyCleanSheets(9);
        when(lineupRepository.countCleanSheets(season, FixtureStatus.FINISHED))
                .thenReturn(List.of(new PlayerCleanSheetRow(7001L, 2001L, 12L)));
        when(statisticRepository.findBySeason(season)).thenReturn(List.of(keeper, other));

        writer.recalculateCleanSheets(season);

        assertThat(keeper.getCleanSheets()).isEqualTo(12);
        assertThat(other.getCleanSheets()).isZero();
    }

    @Test
    void recalculateCleanSheets_keepsATransferredKeeperSeparatePerClub() {
        Team newClub = Team.fromApi(2002L, "Mock City", "MCI", null, null);
        PlayerStatistic atOldClub = PlayerStatistic.fromApi(season, team, player);
        PlayerStatistic atNewClub = PlayerStatistic.fromApi(season, newClub, player);
        when(lineupRepository.countCleanSheets(season, FixtureStatus.FINISHED)).thenReturn(List.of(
                new PlayerCleanSheetRow(7001L, 2001L, 3L),
                new PlayerCleanSheetRow(7001L, 2002L, 2L)));
        when(statisticRepository.findBySeason(season)).thenReturn(List.of(atOldClub, atNewClub));

        writer.recalculateCleanSheets(season);

        assertThat(atOldClub.getCleanSheets())
                .as("summing the two clubs would give both rows five and the season total ten")
                .isEqualTo(3);
        assertThat(atNewClub.getCleanSheets()).isEqualTo(2);
    }

    @Test
    void upsertPlayerStatistics_skipsRowsForUnsyncedTeams() {
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.empty());

        writer.upsertPlayerStatistics(LEAGUE_API_ID, season, List.of(dto(statistics(5, 5))));

        verify(statisticRepository, never()).save(any());
        verify(playerRepository, never()).save(any());
    }

    private static PlayerStatisticsDto.Statistics inCompetition(Long leagueApiId, Integer seasonYear) {
        PlayerStatisticsDto.Statistics base = statistics(12, 4);
        return new PlayerStatisticsDto.Statistics(
                base.team(),
                new LeagueRef(leagueApiId, "Some competition", "Mockland", null, null, seasonYear, null),
                base.games(), null, null, base.goals(), null, null, null, null, null, base.cards(), null);
    }

    @Test
    void upsertPlayerStatistics_doesNotBookAnotherCompetitionsGoalsAgainstThisSeason() {
        writer.upsertPlayerStatistics(LEAGUE_API_ID, season, List.of(dto(inCompetition(9999L, 2026))));

        verify(statisticRepository, never()).save(any(PlayerStatistic.class));
    }

    @Test
    void upsertPlayerStatistics_doesNotBookAnotherSeasonAgainstThisOne() {
        writer.upsertPlayerStatistics(LEAGUE_API_ID, season, List.of(dto(inCompetition(LEAGUE_API_ID, 2025))));

        verify(statisticRepository, never()).save(any(PlayerStatistic.class));
    }

    @Test
    void upsertPlayerStatistics_keepsRowsThatDoNotSayWhichCompetitionTheyAreFrom() {
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(team));
        when(playerRepository.findByApiId(7001L)).thenReturn(Optional.of(player));
        when(statisticRepository.findBySeasonAndTeamAndPlayer(season, team, player)).thenReturn(Optional.empty());
        when(statisticRepository.save(any(PlayerStatistic.class))).thenAnswer(call -> call.getArgument(0));

        writer.upsertPlayerStatistics(LEAGUE_API_ID, season, List.of(dto(inCompetition(null, null))));

        verify(statisticRepository).save(any(PlayerStatistic.class));
    }

    @Test
    void upsertPlayerStatistics_ignoresPlayersWithoutStatistics() {
        writer.upsertPlayerStatistics(LEAGUE_API_ID, season, List.of(dto(null)));

        verify(statisticRepository, never()).save(any());
    }
}
