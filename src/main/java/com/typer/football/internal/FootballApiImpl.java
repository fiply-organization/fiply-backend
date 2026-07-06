package com.typer.football.internal;

import com.typer.football.CompetitionDayCount;
import com.typer.football.CompetitionInfo;
import com.typer.football.FixtureInfo;
import com.typer.football.FixtureResultSnapshot;
import com.typer.football.FootballApi;
import com.typer.football.PlayerCandidate;
import com.typer.football.TeamInfo;
import com.typer.football.internal.domain.Fixture;
import com.typer.football.internal.domain.FixtureEvent;
import com.typer.football.internal.domain.FixtureEventRepository;
import com.typer.football.internal.domain.FixtureRepository;
import com.typer.football.internal.domain.League;
import com.typer.football.internal.domain.LeagueRepository;
import com.typer.football.internal.domain.Player;
import com.typer.football.internal.domain.PlayerEventCount;
import com.typer.football.internal.domain.PlayerRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class FootballApiImpl implements FootballApi {

    private final LeagueRepository leagueRepository;
    private final FixtureRepository fixtureRepository;
    private final FixtureEventRepository fixtureEventRepository;
    private final PlayerRepository playerRepository;
    private final ZoneId displayZone;

    public FootballApiImpl(LeagueRepository leagueRepository,
                           FixtureRepository fixtureRepository,
                           FixtureEventRepository fixtureEventRepository,
                           PlayerRepository playerRepository,
                           @Value("${app.display-zone:Europe/Warsaw}") String displayZone) {
        this.leagueRepository = leagueRepository;
        this.fixtureRepository = fixtureRepository;
        this.fixtureEventRepository = fixtureEventRepository;
        this.playerRepository = playerRepository;
        this.displayZone = ZoneId.of(displayZone);
    }

    @Override
    public List<CompetitionInfo> competitions() {
        return leagueRepository.findAllByOrderByCountryNameAscNameAsc().stream()
                .map(this::toCompetitionInfo)
                .toList();
    }

    @Override
    public List<CompetitionDayCount> fixtureCounts(LocalDate date) {
        OffsetDateTime from = dayStart(date);
        return fixtureRepository.countByLeagueForKickoffRange(from, from.plusDays(1)).stream()
                .map(row -> new CompetitionDayCount(row.leagueApiId(), row.matchCount().intValue()))
                .toList();
    }

    @Override
    public List<FixtureInfo> fixtures(long leagueApiId, LocalDate date) {
        OffsetDateTime from = dayStart(date);
        return fixtureRepository.findByLeagueAndKickoffRange(leagueApiId, from, from.plusDays(1)).stream()
                .map(this::toFixtureInfo)
                .toList();
    }

    @Override
    public Optional<FixtureInfo> fixture(long fixtureApiId) {
        return fixtureRepository.findDetailedByApiId(fixtureApiId).map(this::toFixtureInfo);
    }

    @Override
    public List<PlayerCandidate> fixtureSquads(long fixtureApiId) {
        Optional<Fixture> found = fixtureRepository.findDetailedByApiId(fixtureApiId);
        if (found.isEmpty()) {
            return List.of();
        }
        Fixture fixture = found.get();
        List<Player> players = playerRepository.findByTeamIn(List.of(fixture.getHomeTeam(), fixture.getAwayTeam()));
        Map<Long, Long> goals = toCountMap(fixtureEventRepository.countSeasonGoalsByPlayer(fixture.getSeason()));
        Map<Long, Long> assists = toCountMap(fixtureEventRepository.countSeasonAssistsByPlayer(fixture.getSeason()));
        return players.stream()
                .map(player -> new PlayerCandidate(
                        player.getApiId(),
                        player.getName(),
                        player.getPosition(),
                        player.getShirtNumber(),
                        player.getPhoto(),
                        player.getTeam().getApiId(),
                        goals.getOrDefault(player.getApiId(), 0L).intValue(),
                        assists.getOrDefault(player.getApiId(), 0L).intValue()
                ))
                .sorted(Comparator.comparing(PlayerCandidate::teamApiId)
                        .thenComparing(PlayerCandidate::shirtNumber, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    @Override
    public Optional<FixtureResultSnapshot> resultSnapshot(long fixtureApiId) {
        return fixtureRepository.findDetailedByApiId(fixtureApiId).map(fixture -> {
            List<FixtureEvent> events = fixtureEventRepository.findByFixture(fixture);
            Set<Long> scorers = events.stream()
                    .filter(FixtureEvent::isScoringGoal)
                    .map(FixtureEvent::getPlayerApiId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            Set<Long> assists = events.stream()
                    .filter(FixtureEvent::isScoringGoal)
                    .map(FixtureEvent::getAssistPlayerApiId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            int totalCards = (int) events.stream().filter(FixtureEvent::isCard).count();
            Integer goalsHome = fixture.getFulltimeHome() != null ? fixture.getFulltimeHome() : fixture.getGoalsHome();
            Integer goalsAway = fixture.getFulltimeAway() != null ? fixture.getFulltimeAway() : fixture.getGoalsAway();
            return new FixtureResultSnapshot(
                    fixture.getApiId(),
                    fixture.getStatus(),
                    goalsHome,
                    goalsAway,
                    scorers,
                    assists,
                    totalCards
            );
        });
    }

    private OffsetDateTime dayStart(LocalDate date) {
        return date.atStartOfDay(displayZone).toOffsetDateTime();
    }

    private CompetitionInfo toCompetitionInfo(League league) {
        return new CompetitionInfo(
                league.getApiId(),
                league.getName(),
                league.getType(),
                league.getLogo(),
                league.getCountryName(),
                league.getCountryFlag()
        );
    }

    private FixtureInfo toFixtureInfo(Fixture fixture) {
        return new FixtureInfo(
                fixture.getApiId(),
                fixture.getSeason().getLeague().getApiId(),
                fixture.getKickoffAt(),
                fixture.getStatus(),
                fixture.getElapsed(),
                new TeamInfo(fixture.getHomeTeam().getApiId(), fixture.getHomeTeam().getName(), fixture.getHomeTeam().getLogo()),
                new TeamInfo(fixture.getAwayTeam().getApiId(), fixture.getAwayTeam().getName(), fixture.getAwayTeam().getLogo()),
                fixture.getGoalsHome(),
                fixture.getGoalsAway()
        );
    }

    private Map<Long, Long> toCountMap(List<PlayerEventCount> counts) {
        return counts.stream()
                .collect(Collectors.toMap(PlayerEventCount::playerApiId, PlayerEventCount::total, Long::sum));
    }
}
