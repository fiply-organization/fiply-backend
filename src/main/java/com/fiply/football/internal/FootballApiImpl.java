package com.fiply.football.internal;

import com.fiply.football.BracketLeg;
import com.fiply.football.BracketRound;
import com.fiply.football.BracketTie;
import com.fiply.football.BracketView;
import com.fiply.football.KnockoutRound;
import com.fiply.football.LivePeriod;
import com.fiply.football.CandidateRef;
import com.fiply.football.CompetitionInfo;
import com.fiply.football.CompetitionLeaders;
import com.fiply.football.FixtureEventInfo;
import com.fiply.football.FixtureForm;
import com.fiply.football.FixtureInfo;
import com.fiply.football.FixtureLineups;
import com.fiply.football.FixtureResultSnapshot;
import com.fiply.football.FixtureStatus;
import com.fiply.football.FixtureStatistics;
import com.fiply.football.FootballApi;
import com.fiply.football.PlayerCandidate;
import com.fiply.football.PlayerPastSeason;
import com.fiply.football.QualificationZone;
import com.fiply.football.SeasonInfo;
import com.fiply.football.SeasonOutcome;
import com.fiply.football.StandingRow;
import com.fiply.football.TeamCandidate;
import com.fiply.football.TeamInfo;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.SearchText;
import com.fiply.football.internal.domain.FixtureEvent;
import com.fiply.football.internal.domain.FixtureEventRepository;
import com.fiply.football.internal.domain.FixtureLineup;
import com.fiply.football.internal.domain.FixtureSide;
import com.fiply.football.internal.domain.FixtureLineupPlayer;
import com.fiply.football.internal.domain.FixtureLineupRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.FixtureStatistic;
import com.fiply.football.internal.domain.BracketPathRepository;
import com.fiply.football.internal.domain.BracketPathTie;
import com.fiply.football.internal.domain.FixtureStatisticRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.LeagueRepository;
import com.fiply.football.internal.domain.Player;
import com.fiply.football.internal.domain.PlayerCleanSheetCount;
import com.fiply.football.internal.domain.PlayerEventCount;
import com.fiply.football.internal.domain.PlayerLineupNumber;
import com.fiply.football.internal.domain.RoundTally;
import com.fiply.football.internal.domain.SeasonRoundKickoff;
import com.fiply.football.internal.domain.PlayerRepository;
import com.fiply.football.internal.domain.SquadMember;
import com.fiply.football.internal.domain.SquadMemberRepository;
import com.fiply.football.internal.domain.PlayerSeasonTotal;
import com.fiply.football.internal.domain.PlayerStatistic;
import com.fiply.football.internal.domain.PlayerStatisticRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.domain.SeasonTableShape;
import com.fiply.football.internal.domain.Standing;
import com.fiply.shared.game.CompetitionSeason;
import com.fiply.shared.game.SeasonMarketType;
import com.fiply.football.internal.domain.StandingRepository;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamRepository;
import com.fiply.football.internal.sync.SeasonProgress;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@Slf4j
@Transactional(readOnly = true)
public class FootballApiImpl implements FootballApi {

    private static final String SEASON_KEY = "#a1 == null ? #a0 : #a0 + ':' + #a1";
    private static final Limit LEADERBOARD_SIZE = Limit.of(5);
    private static final Limit PICKER_SIZE = Limit.of(50);
    private static final OffsetDateTime NO_CURSOR_KICKOFF = OffsetDateTime.parse("1970-01-01T00:00:00Z");
    private static final Duration LINEUPS_AVAILABLE_BEFORE_KICKOFF = Duration.ofHours(1);
    private static final String GOALKEEPER_POSITION = "Goalkeeper";
    private static final String DEFENDER_POSITION = "Defender";

    private static final Set<String> EXTRA_TIME_STATUSES = Set.of("ET", "BT", "P", "AET", "PEN");
    private static final Comparator<FixtureEvent> TIMELINE_ORDER =
            Comparator.comparing(FixtureEvent::period)
                    .thenComparingInt(FixtureEvent::getMinute)
                    .thenComparing(event -> event.getExtraMinute() == null ? 0 : event.getExtraMinute())
                    .thenComparing(FixtureEvent::getId, Comparator.nullsLast(Comparator.naturalOrder()));

    private final LeagueRepository leagueRepository;
    private final SeasonRepository seasonRepository;
    private final FixtureRepository fixtureRepository;
    private final FixtureEventRepository fixtureEventRepository;
    private final PlayerRepository playerRepository;
    private final SquadMemberRepository squadMemberRepository;
    private final StandingRepository standingRepository;
    private final PlayerStatisticRepository playerStatisticRepository;
    private final TeamRepository teamRepository;
    private final FixtureLineupRepository lineupRepository;
    private final FixtureStatisticRepository fixtureStatisticRepository;
    private final BracketPathRepository bracketPathRepository;
    private final FixtureFormAssembler formAssembler;
    private final MediaUrls mediaUrls;
    private final PickerHistory pickerHistory;
    private final TeamKits teamKits;
    private final Clock clock;
    private final ZoneId displayZone;
    private final Set<Long> knockoutLeagueApiIds;
    private final Set<Long> nationalTeamTournamentApiIds;
    private final boolean personPhotos;

    public FootballApiImpl(LeagueRepository leagueRepository,
                           SeasonRepository seasonRepository,
                           FixtureRepository fixtureRepository,
                           FixtureEventRepository fixtureEventRepository,
                           PlayerRepository playerRepository,
                           SquadMemberRepository squadMemberRepository,
                           StandingRepository standingRepository,
                           PlayerStatisticRepository playerStatisticRepository,
                           TeamRepository teamRepository,
                           FixtureLineupRepository lineupRepository,
                           FixtureStatisticRepository fixtureStatisticRepository,
                           BracketPathRepository bracketPathRepository,
                           FixtureFormAssembler formAssembler,
                           MediaUrls mediaUrls,
                           PickerHistory pickerHistory,
                           TeamKits teamKits,
                           Clock clock,
                           @Value("${app.display-zone:Europe/Warsaw}") String displayZone,
                           @Value("${app.football.knockout-league-ids:}") Set<Long> knockoutLeagueApiIds,
                           @Value("${app.football.national-team-tournament-ids:}") Set<Long> nationalTeamTournamentApiIds,
                           @Value("${app.football.person-photos:false}") boolean personPhotos) {
        this.knockoutLeagueApiIds = Set.copyOf(knockoutLeagueApiIds);
        this.nationalTeamTournamentApiIds = Set.copyOf(nationalTeamTournamentApiIds);
        this.personPhotos = personPhotos;
        this.leagueRepository = leagueRepository;
        this.seasonRepository = seasonRepository;
        this.fixtureRepository = fixtureRepository;
        this.fixtureEventRepository = fixtureEventRepository;
        this.playerRepository = playerRepository;
        this.squadMemberRepository = squadMemberRepository;
        this.standingRepository = standingRepository;
        this.playerStatisticRepository = playerStatisticRepository;
        this.teamRepository = teamRepository;
        this.lineupRepository = lineupRepository;
        this.fixtureStatisticRepository = fixtureStatisticRepository;
        this.bracketPathRepository = bracketPathRepository;
        this.formAssembler = formAssembler;
        this.mediaUrls = mediaUrls;
        this.pickerHistory = pickerHistory;
        this.teamKits = teamKits;
        this.clock = clock;
        this.displayZone = ZoneId.of(displayZone);
    }

    @Override
    @Cacheable(cacheNames = FootballCacheConfig.COMPETITIONS, key = "'all'")
    public List<CompetitionInfo> competitions() {
        Map<Long, Season> currentSeasons = seasonRepository.findCurrentWithLeague().stream()
                .collect(Collectors.toMap(season -> season.getLeague().getApiId(), Function.identity(), (first, second) -> first));
        Map<Long, SeasonTableShape> shapes = tableShapes(currentSeasons.values());
        Map<Long, List<RoundTally>> rounds = currentSeasons.isEmpty() ? Map.of()
                : fixtureRepository.findRoundTallies(currentSeasons.values()).stream()
                        .collect(Collectors.groupingBy(RoundTally::seasonId));
        Set<Long> withKnockout = rounds.entrySet().stream()
                .filter(entry -> entry.getValue().stream().anyMatch(tally -> isKnockoutRound(tally.round())))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
        Map<Long, Season> previousSeasons = previousSeasons(currentSeasons);
        return leagueRepository.findAllByOrderByCountryNameAscNameAsc().stream()
                .map(league -> toCompetitionInfo(league, currentSeasons.get(league.getApiId()),
                        previousSeasons.get(league.getApiId()), shapes, withKnockout, rounds))
                .toList();
    }

    private Map<Long, Season> previousSeasons(Map<Long, Season> currentSeasons) {
        Map<Long, Season> previous = new HashMap<>();
        for (Season season : seasonRepository.findPastWithHistory()) {
            long leagueApiId = season.getLeague().getApiId();
            Season current = currentSeasons.get(leagueApiId);
            if (current == null || season.getYear() >= current.getYear()) {
                continue;
            }
            previous.merge(leagueApiId, season, (kept, other) -> other.getYear() > kept.getYear() ? other : kept);
        }
        return previous;
    }

    @Override
    @Cacheable(cacheNames = FootballCacheConfig.FIXTURE_DAY, key = "#a0 + ':' + (#a1 == null ? '' : #a1.id)")
    public List<FixtureInfo> fixtures(LocalDate date, ZoneId zone) {
        return fixturesBetween(date, date.plusDays(1), zone, fixtureRepository::findByKickoffRange);
    }

    @Override
    @Cacheable(cacheNames = FootballCacheConfig.FIXTURE_MONTH, key = "#a0 + ':' + (#a1 == null ? '' : #a1.id)")
    public List<FixtureInfo> fixtures(YearMonth month, ZoneId zone) {
        return fixturesBetween(month.atDay(1), month.plusMonths(1).atDay(1), zone,
                fixtureRepository::findByKickoffRange);
    }

    private List<FixtureInfo> fixturesBetween(LocalDate firstDay, LocalDate dayAfter, ZoneId zone,
                                              BiFunction<OffsetDateTime, OffsetDateTime, List<Fixture>> query) {
        ZoneId dayZone = zone == null ? displayZone : zone;
        return query.apply(dayStart(firstDay, dayZone), dayStart(dayAfter, dayZone)).stream()
                .map(fixture -> toFixtureInfo(fixture, dayZone))
                .toList();
    }

    @Override
    public List<FixtureInfo> fixtures(Collection<Long> apiIds) {
        if (apiIds.isEmpty()) {
            return List.of();
        }
        return fixtureRepository.findDetailedByApiIds(apiIds).stream()
                .map(this::toFixtureInfo)
                .toList();
    }

    @Override
    public List<FixtureInfo> startedFixtures(long leagueApiId, int seasonYear, OffsetDateTime beforeKickoff,
                                              Long beforeApiId, int limit) {
        boolean fromStart = beforeKickoff == null;
        return fixtureRepository.findStartedPage(leagueApiId, seasonYear, fromStart,
                        fromStart ? NO_CURSOR_KICKOFF : beforeKickoff, fromStart ? 0L : beforeApiId, Limit.of(limit))
                .stream()
                .map(this::toFixtureInfo)
                .toList();
    }

    @Override
    public long countStartedFixtures(long leagueApiId, int seasonYear) {
        return fixtureRepository.countStarted(leagueApiId, seasonYear);
    }

    @Override
    public Optional<FixtureInfo> fixture(long fixtureApiId) {
        return fixtureRepository.findDetailedByApiId(fixtureApiId).map(this::toFixtureInfo);
    }

    @Override
    @Cacheable(cacheNames = FootballCacheConfig.FIXTURE_SQUADS, key = "#a0", unless = "#result == null")
    public Optional<List<PlayerCandidate>> fixtureSquads(long fixtureApiId) {
        return fixtureRepository.findDetailedByApiId(fixtureApiId).map(this::squadOf);
    }

    private List<PlayerCandidate> squadOf(Fixture fixture) {
        List<SquadMember> members = squadMemberRepository.findWithPlayersByTeamIn(
                List.of(fixture.getHomeTeam(), fixture.getAwayTeam()));
        Map<Long, FixtureLineups.Kit> kits = matchKits(fixture, lineupsByTeam(fixture.getApiId()));
        Set<Long> squad = members.stream().map(member -> member.getPlayer().getApiId()).collect(Collectors.toSet());
        Map<Long, Long> goals = toCountMap(fixtureEventRepository.countSeasonGoalsByPlayer(fixture.getSeason(), squad));
        Map<Long, Long> assists = toCountMap(fixtureEventRepository.countSeasonAssistsByPlayer(fixture.getSeason(), squad));
        Map<Long, Integer> cleanSheets = toCleanSheetMap(
                playerStatisticRepository.countSeasonCleanSheetsByPlayer(fixture.getSeason(), squad));
        String seasonLabel = SeasonLabels.of(fixture.getSeason());
        return members.stream()
                .map(member -> toSquadCandidate(member, goals, assists, cleanSheets, seasonLabel,
                        kits.get(member.getTeam().getApiId())))
                .sorted(Comparator.comparing(PlayerCandidate::teamApiId)
                        .thenComparing(PlayerCandidate::shirtNumber, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private PlayerCandidate toSquadCandidate(SquadMember member, Map<Long, Long> goals,
                                                    Map<Long, Long> assists, Map<Long, Integer> cleanSheets,
                                                    String seasonLabel, FixtureLineups.Kit kit) {
        Player player = member.getPlayer();
        return new PlayerCandidate(
                player.getApiId(),
                player.getName(),
                player.getPosition(),
                member.getShirtNumber(),
                personPhoto(player.getPhoto()),
                member.getTeam().getApiId(),
                goals.getOrDefault(player.getApiId(), 0L).intValue(),
                assists.getOrDefault(player.getApiId(), 0L).intValue(),
                cleanSheets.getOrDefault(player.getApiId(), 0),
                seasonLabel,
                null,
                null,
                kit);
    }

    private Map<Long, FixtureLineup> lineupsByTeam(long fixtureApiId) {
        return lineupRepository.findByFixtureApiId(fixtureApiId).stream()
                .collect(Collectors.toMap(lineup -> lineup.getTeam().getApiId(), Function.identity(), (first, second) -> first));
    }

    private Map<Long, FixtureLineups.Kit> matchKits(Fixture fixture, Map<Long, FixtureLineup> lineups) {
        long home = fixture.getHomeTeam().getApiId();
        long away = fixture.getAwayTeam().getApiId();
        TeamKits.Defaults defaults = teamKits.defaultsOf(List.of(home, away), fixture.getSeason().getYear());
        TeamKits.MatchKits worn = TeamKits.matchKits(lineups.get(home), defaults.options(home, FixtureSide.HOME),
                lineups.get(away), defaults.options(away, FixtureSide.AWAY));
        Map<Long, FixtureLineups.Kit> kits = new HashMap<>();
        kits.put(home, worn.home());
        kits.put(away, worn.away());
        return kits;
    }

    @Override
    public Optional<List<FixtureEventInfo>> fixtureEvents(long fixtureApiId) {
        return fixtureRepository.findDetailedByApiId(fixtureApiId)
                .map(fixture -> fixtureEventRepository.findByFixture(fixture).stream()
                        .sorted(TIMELINE_ORDER)
                        .map(FootballApiImpl::toEventInfo)
                        .toList());
    }

    @Override
    @Cacheable(cacheNames = FootballCacheConfig.FIXTURE_LINEUPS, key = "#a0", unless = "#result == null")
    public Optional<FixtureLineups> fixtureLineups(long fixtureApiId) {
        return fixtureRepository.findDetailedByApiId(fixtureApiId).map(fixture -> {
            Map<Long, FixtureLineup> byTeam = lineupsByTeam(fixtureApiId);
            Map<Long, FixtureLineups.Kit> kits = matchKits(fixture, byTeam);
            Map<Long, PlayerCandidate> seasonNumbers = squadOf(fixture).stream()
                    .collect(Collectors.toMap(PlayerCandidate::apiId, Function.identity(), (first, second) -> first));
            return new FixtureLineups(
                    fixtureApiId,
                    fixture.getKickoffAt().minus(LINEUPS_AVAILABLE_BEFORE_KICKOFF),
                    !byTeam.isEmpty(),
                    toTeamLineup(fixture.getHomeTeam(), byTeam.get(fixture.getHomeTeam().getApiId()), seasonNumbers,
                            kits.get(fixture.getHomeTeam().getApiId())),
                    toTeamLineup(fixture.getAwayTeam(), byTeam.get(fixture.getAwayTeam().getApiId()), seasonNumbers,
                            kits.get(fixture.getAwayTeam().getApiId())));
        });
    }

    @Override
    @Cacheable(cacheNames = FootballCacheConfig.FIXTURE_STATISTICS, key = "#a0", unless = "#result == null")
    public Optional<FixtureStatistics> fixtureStatistics(long fixtureApiId) {
        return fixtureRepository.findDetailedByApiId(fixtureApiId).map(fixture -> {
            Map<Long, FixtureStatistic> byTeam = fixtureStatisticRepository.findByFixtureApiId(fixtureApiId).stream()
                    .collect(Collectors.toMap(row -> row.getTeam().getApiId(), Function.identity(), (first, second) -> first));
            return new FixtureStatistics(
                    fixtureApiId,
                    !byTeam.isEmpty(),
                    toTeamStatistics(fixture.getHomeTeam(), byTeam.get(fixture.getHomeTeam().getApiId())),
                    toTeamStatistics(fixture.getAwayTeam(), byTeam.get(fixture.getAwayTeam().getApiId())));
        });
    }

    @Override
    @Cacheable(cacheNames = FootballCacheConfig.FIXTURE_FORM, key = "#a0 + ':' + #a1", unless = "#result == null")
    public Optional<FixtureForm> fixtureForm(long fixtureApiId, Long competitionApiId) {
        return fixtureRepository.findDetailedByApiId(fixtureApiId)
                .map(fixture -> formAssembler.assemble(fixture, competitionApiId));
    }

    @Override
    public Optional<SeasonInfo> currentSeason(long leagueApiId) {
        return seasonRepository.findByLeague_ApiIdAndCurrentTrue(leagueApiId)
                .map(season -> toSeasonInfo(season, tableShapes(List.of(season)),
                        leaguePhaseSchedules(List.of(season))));
    }

    @Override
    public Optional<SeasonInfo> season(long leagueApiId, int seasonYear) {
        return seasonRepository.findByLeague_ApiIdAndYear(leagueApiId, seasonYear)
                .map(season -> toSeasonInfo(season, tableShapes(List.of(season)),
                        leaguePhaseSchedules(List.of(season))));
    }

    @Override
    public List<SeasonInfo> seasons(Collection<CompetitionSeason> wanted) {
        if (wanted.isEmpty()) {
            return List.of();
        }
        Set<CompetitionSeason> keys = Set.copyOf(wanted);
        List<Season> seasons = seasonRepository.findWithLeagueByLeagueApiIdsAndYears(
                        keys.stream().map(CompetitionSeason::leagueApiId).collect(Collectors.toSet()),
                        keys.stream().map(CompetitionSeason::seasonYear).collect(Collectors.toSet())).stream()
                .filter(season -> keys.contains(new CompetitionSeason(season.getLeague().getApiId(), season.getYear())))
                .toList();
        if (seasons.isEmpty()) {
            return List.of();
        }
        Map<Long, SeasonTableShape> shapes = tableShapes(seasons);
        Map<Long, LeaguePhaseSchedule> schedules = leaguePhaseSchedules(seasons);
        return seasons.stream()
                .map(season -> toSeasonInfo(season, shapes, schedules))
                .toList();
    }

    @Override
    public List<SeasonInfo> currentSeasons() {
        List<Season> seasons = seasonRepository.findCurrentWithLeague();
        if (seasons.isEmpty()) {
            return List.of();
        }
        Map<Long, SeasonTableShape> shapes = tableShapes(seasons);
        Map<Long, LeaguePhaseSchedule> schedules = leaguePhaseSchedules(seasons);
        return seasons.stream()
                .map(season -> toSeasonInfo(season, shapes, schedules))
                .toList();
    }

    @Override
    public Set<Long> seasonTeamApiIds(long leagueApiId) {
        return teamRepository.searchByCompetition(leagueApiId, "").stream()
                .map(Team::getApiId)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Set<Long> seasonPlayerApiIds(long leagueApiId) {
        return seasonRepository.findByLeague_ApiIdAndCurrentTrue(leagueApiId)
                .map(playerStatisticRepository::findPlayerApiIdsBySeason)
                .orElseGet(Set::of);
    }

    @Override
    public Optional<SeasonOutcome> finishedSeasonOutcome(long leagueApiId, int seasonYear) {
        return seasonRepository.findByLeague_ApiIdAndYear(leagueApiId, seasonYear)
                .filter(this::hasEnded)
                .map(season -> {
                    SeasonTableShape shape = tableShapes(List.of(season)).get(season.getId());
                    List<Standing> table = standingRepository.findBySeasonOrderByRank(season);
                    boolean singleTable = shape != null && shape.singleTable();
                    Fixture decider = finalOf(season);
                    boolean decidedByFinal = isDecidedByFinal(season.getLeague());
                    boolean leaguePhase = singleTable && hasLeaguePhase(season.getLeague());
                    return new SeasonOutcome(
                            leagueApiId,
                            seasonYear,
                            seasonWinner(leagueApiId, season, decider, table, singleTable, decidedByFinal),
                            seasonRunnerUp(decider, table, singleTable, decidedByFinal),
                            relegated(table, singleTable && shape.relegationZone()),
                            leaguePhase && !table.isEmpty() ? table.getFirst().getTeam().getApiId() : null,
                            leaguePhase && !table.isEmpty() ? table.getLast().getTeam().getApiId() : null,
                            leaders(playerStatisticRepository.findSeasonGoalTotals(season)),
                            leaders(playerStatisticRepository.findSeasonAssistTotals(season)),
                            leaders(playerStatisticRepository.findSeasonCleanSheetTotals(season, GOALKEEPER_POSITION)),
                            leaders(playerStatisticRepository.findSeasonCleanSheetTotals(season, DEFENDER_POSITION)),
                            decidedByFinal,
                            lastMatchDay(season));
                });
    }

    private Fixture finalOf(Season season) {
        return CompetitionFormat.playedFinal(fixtureRepository, season).orElse(null);
    }

    private Long seasonWinner(long leagueApiId, Season season, Fixture decider, List<Standing> table,
                              boolean singleTable, boolean decidedByFinal) {
        if (decider != null) {
            Long winner = decider.winnerTeamApiId();
            if (winner == null) {
                log.warn("Season {}/{} ended on a final that reports no winner, fixture apiId={}",
                        leagueApiId, season.getYear(), decider.getApiId());
            }
            return winner;
        }
        if (decidedByFinal) {
            log.warn("Season {}/{} is decided by a final we never synced, leaving its team markets unresolved",
                    leagueApiId, season.getYear());
            return null;
        }
        return singleTable && !table.isEmpty() ? table.getFirst().getTeam().getApiId() : null;
    }

    private static Long seasonRunnerUp(Fixture decider, List<Standing> table, boolean singleTable,
                                       boolean decidedByFinal) {
        if (decider != null) {
            return decider.loserTeamApiId();
        }
        return !decidedByFinal && singleTable && table.size() > 1
                ? table.get(1).getTeam().getApiId()
                : null;
    }

    private static Set<Long> relegated(List<Standing> table, boolean relegates) {
        if (!relegates || table.isEmpty()) {
            return Set.of();
        }
        Standing last = table.getLast();
        if (last.getZone() != QualificationZone.RELEGATION || last.getDescription() == null) {
            return Set.of(last.getTeam().getApiId());
        }
        return table.stream()
                .filter(row -> row.getZone() == QualificationZone.RELEGATION)
                .filter(row -> last.getDescription().equalsIgnoreCase(row.getDescription()))
                .map(row -> row.getTeam().getApiId())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static Set<Long> leaders(List<PlayerSeasonTotal> totals) {
        if (totals.isEmpty()) {
            return Set.of();
        }
        long top = totals.getFirst().total();
        return totals.stream()
                .takeWhile(row -> row.total() == top)
                .map(PlayerSeasonTotal::playerApiId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private Map<Long, SeasonTableShape> tableShapes(Collection<Season> seasons) {
        return standingRepository.findTableShapes(seasons).stream()
                .collect(Collectors.toMap(SeasonTableShape::seasonId, shape -> shape));
    }

    private SeasonInfo toSeasonInfo(Season season, Map<Long, SeasonTableShape> shapes,
                                    Map<Long, LeaguePhaseSchedule> schedules) {
        boolean knockout = isKnockout(season.getLeague());
        SeasonTableShape shape = shapes.get(season.getId());
        LeaguePhaseSchedule schedule = season.getId() == null
                ? LeaguePhaseSchedule.UNKNOWN
                : schedules.getOrDefault(season.getId(), LeaguePhaseSchedule.UNKNOWN);
        return new SeasonInfo(
                season.getLeague().getApiId(),
                season.getYear(),
                SeasonLabels.of(season),
                seasonStart(season),
                shape == null ? !knockout : shape.singleTable(),
                shape == null ? !knockout : shape.relegationZone(),
                knockout,
                isDecidedByFinal(season.getLeague()),
                schedule.leaguePhaseStartsAt(),
                schedule.bracketStartsAt(),
                schedule.playOffsOver());
    }

    private Map<Long, LeaguePhaseSchedule> leaguePhaseSchedules(Collection<Season> seasons) {
        List<Season> withLeaguePhase = seasons.stream()
                .filter(season -> hasLeaguePhase(season.getLeague()))
                .toList();
        if (withLeaguePhase.isEmpty()) {
            return Map.of();
        }
        return fixtureRepository.findRoundSchedules(withLeaguePhase).stream()
                .collect(Collectors.groupingBy(SeasonRoundKickoff::seasonId,
                        Collectors.collectingAndThen(Collectors.toList(), LeaguePhaseSchedule::of)));
    }

    private boolean isKnockout(League league) {
        return CompetitionFormat.isKnockout(league, knockoutLeagueApiIds);
    }

    private boolean hasLeaguePhase(League league) {
        return CompetitionFormat.hasLeaguePhase(league, knockoutLeagueApiIds);
    }

    private boolean isDecidedByFinal(League league) {
        return CompetitionFormat.isDecidedByFinal(league, knockoutLeagueApiIds);
    }

    private OffsetDateTime seasonStart(Season season) {
        Optional<OffsetDateTime> earliestKickoff = fixtureRepository.findEarliestKickoff(season);
        if (season.getStartDate() == null) {
            return earliestKickoff.orElse(null);
        }
        return earliestKickoff
                .filter(kickoff -> kickoff.atZoneSameInstant(displayZone).toLocalDate().equals(season.getStartDate()))
                .orElseGet(() -> dayStart(season.getStartDate(), displayZone));
    }

    private LocalDate lastMatchDay(Season season) {
        LocalDate endDate = season.getEndDate();
        return fixtureRepository.findKickoffSpans(List.of(season)).stream()
                .map(span -> span.lastKickoff().atZoneSameInstant(displayZone).toLocalDate())
                .filter(lastKickoff -> lastKickoff.isAfter(endDate))
                .findFirst()
                .orElse(endDate);
    }

    private boolean hasEnded(Season season) {
        return season.getEndDate() != null && season.getEndDate().isBefore(LocalDate.now(clock))
                && (!isDecidedByFinal(season.getLeague()) || finalOf(season) != null)
                && !fixtureRepository.existsBySeasonAndStatusIn(season, SeasonProgress.STILL_TO_PLAY);
    }

    @Override
    @Cacheable(cacheNames = FootballCacheConfig.COMPETITION_STANDINGS, key = SEASON_KEY)
    public List<StandingRow> standings(long leagueApiId, Integer seasonYear) {
        boolean leaguePhase = knockoutLeagueApiIds.contains(leagueApiId);
        Optional<Season> season = seasonOrCurrent(leagueApiId, seasonYear);
        List<Standing> rows = season.map(standingRepository::findBySeasonOrderByRank).orElse(List.of());
        boolean groupStage = !leaguePhase && rows.stream().map(Standing::getGroupLabel).distinct().count() > 1;
        Map<Standing, QualificationZone> zones = new LinkedHashMap<>();
        rows.forEach(standing -> zones.put(standing, zoneOf(standing, leaguePhase, groupStage)));
        if (zones.containsValue(QualificationZone.BEST_THIRD)) {
            settleThirds(season.orElseThrow(), zones);
        }
        return rows.stream()
                .map(standing -> toStandingRow(standing, zones.get(standing)))
                .toList();
    }

    private void settleThirds(Season season, Map<Standing, QualificationZone> zones) {
        List<Fixture> fixtures = fixtureRepository.findSeasonFixturesWithTeams(season);
        OffsetDateTime tableStageStarts = tableStageStart(fixtures);
        Set<Long> inBracket = new HashSet<>();
        for (Fixture fixture : fixtures) {
            if (KnockoutRound.of(fixture.getRound()).isPresent() && !isQualifying(fixture, tableStageStarts)) {
                inBracket.add(fixture.getHomeTeam().getApiId());
                inBracket.add(fixture.getAwayTeam().getApiId());
            }
        }
        boolean bracketDrawn = zones.entrySet().stream()
                .filter(entry -> entry.getValue() == QualificationZone.KNOCKOUT_DIRECT)
                .allMatch(entry -> inBracket.contains(entry.getKey().getTeam().getApiId()))
                && !inBracket.isEmpty();
        if (!bracketDrawn) {
            return;
        }
        zones.replaceAll((standing, zone) -> zone != QualificationZone.BEST_THIRD ? zone
                : inBracket.contains(standing.getTeam().getApiId())
                ? QualificationZone.KNOCKOUT_DIRECT
                : QualificationZone.ELIMINATED);
    }

    @Override
    @Cacheable(cacheNames = FootballCacheConfig.COMPETITION_BRACKET, key = SEASON_KEY)
    public BracketView bracket(long leagueApiId, Integer seasonYear) {
        Optional<Season> chosen = seasonOrCurrent(leagueApiId, seasonYear);
        if (chosen.isEmpty()) {
            return new BracketView(leagueApiId, null, null, List.of());
        }
        Season season = chosen.get();
        boolean cup = isKnockout(season.getLeague());
        List<Fixture> fixtures = fixtureRepository.findSeasonFixturesWithTeams(season);
        OffsetDateTime tableStageStarts = tableStageStart(fixtures);
        boolean afterLeaguePhase = fixtures.stream()
                .anyMatch(fixture -> KnockoutRound.namesLeaguePhase(fixture.getRound()));
        Map<String, List<Fixture>> byRound = new LinkedHashMap<>();
        for (Fixture fixture : fixtures) {
            if (belongsToBracket(fixture, cup) && !isQualifying(fixture, tableStageStarts)) {
                byRound.computeIfAbsent(fixture.getRound(), round -> new ArrayList<>()).add(fixture);
            }
        }
        List<BracketRound> rounds = new ArrayList<>(byRound.size());
        List<BracketTie> previous = List.of();
        for (Map.Entry<String, List<Fixture>> round : byRound.entrySet()) {
            List<BracketTie> ties = new ArrayList<>();
            for (List<Fixture> legs : byPairing(round.getValue())) {
                ties.add(toTie(legs, previous));
            }
            KnockoutRound code = KnockoutRound.of(round.getKey(), afterLeaguePhase).orElse(KnockoutRound.OTHER);
            rounds.add(new BracketRound(code, round.getKey(), rounds.size(), List.copyOf(ties)));
            if (code != KnockoutRound.THIRD_PLACE) {
                previous = ties;
            }
        }
        return new BracketView(leagueApiId, season.getYear(), SeasonLabels.of(season), alongPath(season, rounds));
    }

    private List<BracketRound> alongPath(Season season, List<BracketRound> rounds) {
        List<BracketPathTie> path = bracketPathRepository.findBySeasonOrderByPosition(season);
        if (path.isEmpty()) {
            return List.copyOf(rounds);
        }
        return BracketPathLayout.apply(rounds, path.getFirst().getRound(), path.stream()
                .map(tie -> Set.of(tie.getFirstTeamApiId(), tie.getSecondTeamApiId()))
                .toList());
    }

    private static boolean belongsToBracket(Fixture fixture, boolean cup) {
        return KnockoutRound.of(fixture.getRound())
                .filter(code -> cup || code != KnockoutRound.OTHER)
                .isPresent();
    }

    private static OffsetDateTime tableStageStart(List<Fixture> fixtures) {
        return fixtures.stream()
                .filter(fixture -> KnockoutRound.of(fixture.getRound()).isEmpty())
                .map(Fixture::getKickoffAt)
                .filter(Objects::nonNull)
                .min(OffsetDateTime::compareTo)
                .orElse(null);
    }

    private static boolean isQualifying(Fixture fixture, OffsetDateTime tableStageStarts) {
        if (fixture.getRound().toLowerCase(Locale.ROOT).contains("qualif")) {
            return true;
        }
        return tableStageStarts != null && fixture.getKickoffAt() != null
                && fixture.getKickoffAt().isBefore(tableStageStarts);
    }

    private static Collection<List<Fixture>> byPairing(List<Fixture> round) {
        Map<String, List<Fixture>> byPair = new LinkedHashMap<>();
        for (Fixture fixture : round) {
            long home = fixture.getHomeTeam().getApiId();
            long away = fixture.getAwayTeam().getApiId();
            String pair = Math.min(home, away) + ":" + Math.max(home, away);
            byPair.computeIfAbsent(pair, key -> new ArrayList<>()).add(fixture);
        }
        return byPair.values();
    }

    private BracketTie toTie(List<Fixture> legs, List<BracketTie> previous) {
        Fixture opener = legs.getFirst();
        Team home = opener.getHomeTeam();
        Team away = opener.getAwayTeam();
        Aggregate aggregate = aggregate(legs, away.getApiId());
        return new BracketTie(
                opener.getApiId(),
                toTeamInfo(home),
                toTeamInfo(away),
                aggregate.home(),
                aggregate.away(),
                aggregate.penaltyHome(),
                aggregate.penaltyAway(),
                tieWinner(legs, aggregate, home.getApiId(), away.getApiId()),
                legs.stream().map(FootballApiImpl::toLeg).toList(),
                feeders(previous, home.getApiId(), away.getApiId()));
    }

    private static Aggregate aggregate(List<Fixture> legs, long awayApiId) {
        Integer home = null;
        Integer away = null;
        Integer penaltyHome = null;
        Integer penaltyAway = null;
        for (Fixture leg : legs) {
            boolean flipped = leg.getHomeTeam().getApiId() == awayApiId;
            if (leg.getGoalsHome() == null || leg.getGoalsAway() == null) {
                continue;
            }
            home = (home == null ? 0 : home) + (flipped ? leg.getGoalsAway() : leg.getGoalsHome());
            away = (away == null ? 0 : away) + (flipped ? leg.getGoalsHome() : leg.getGoalsAway());
            if (leg.getPenaltyHome() != null && leg.getPenaltyAway() != null) {
                penaltyHome = flipped ? leg.getPenaltyAway() : leg.getPenaltyHome();
                penaltyAway = flipped ? leg.getPenaltyHome() : leg.getPenaltyAway();
            }
        }
        return new Aggregate(home, away, penaltyHome, penaltyAway);
    }

    private static Long tieWinner(List<Fixture> legs, Aggregate aggregate, long homeApiId, long awayApiId) {
        if (legs.size() == 1) {
            return legs.getFirst().winnerTeamApiId();
        }
        if (legs.stream().anyMatch(leg -> leg.getStatus() != FixtureStatus.FINISHED)
                || aggregate.home() == null || aggregate.away() == null) {
            return null;
        }
        if (aggregate.home() > aggregate.away()) {
            return homeApiId;
        }
        if (aggregate.home() < aggregate.away()) {
            return awayApiId;
        }
        if (aggregate.penaltyHome() == null || aggregate.penaltyAway() == null
                || aggregate.penaltyHome().equals(aggregate.penaltyAway())) {
            return null;
        }
        return aggregate.penaltyHome() > aggregate.penaltyAway() ? homeApiId : awayApiId;
    }

    private static List<Long> feeders(List<BracketTie> previous, long homeApiId, long awayApiId) {
        return previous.stream()
                .filter(tie -> played(tie, homeApiId) || played(tie, awayApiId))
                .map(BracketTie::id)
                .toList();
    }

    private static boolean played(BracketTie tie, long teamApiId) {
        return tie.home().apiId() == teamApiId || tie.away().apiId() == teamApiId;
    }

    private static BracketLeg toLeg(Fixture leg) {
        return new BracketLeg(
                leg.getApiId(),
                leg.getHomeTeam().getApiId(),
                leg.getAwayTeam().getApiId(),
                leg.getKickoffAt(),
                leg.getStatus(),
                leg.getGoalsHome(),
                leg.getGoalsAway(),
                leg.getPenaltyHome(),
                leg.getPenaltyAway(),
                leg.getStatus() == FixtureStatus.LIVE ? leg.getElapsed() : null,
                leg.getStatus() == FixtureStatus.LIVE ? leg.getElapsedExtra() : null);
    }

    private record Aggregate(Integer home, Integer away, Integer penaltyHome, Integer penaltyAway) {
    }

    @Override
    @Cacheable(cacheNames = FootballCacheConfig.COMPETITION_LEADERS, key = SEASON_KEY)
    public CompetitionLeaders competitionLeaders(long leagueApiId, Integer seasonYear) {
        Optional<Season> chosen = seasonOrCurrent(leagueApiId, seasonYear);
        if (chosen.isEmpty()) {
            return new CompetitionLeaders(List.of(), List.of(), List.of(), List.of());
        }
        Season season = chosen.get();
        List<PlayerSeasonTotal> scorers = playerStatisticRepository.findTopScorers(season, LEADERBOARD_SIZE);
        List<PlayerSeasonTotal> assists = playerStatisticRepository.findTopAssists(season, LEADERBOARD_SIZE);
        List<PlayerSeasonTotal> goalkeepers =
                playerStatisticRepository.findTopCleanSheets(season, GOALKEEPER_POSITION, LEADERBOARD_SIZE);
        List<PlayerSeasonTotal> defenders =
                playerStatisticRepository.findTopCleanSheets(season, DEFENDER_POSITION, LEADERBOARD_SIZE);
        Set<Long> playerApiIds = Stream.of(scorers, assists, goalkeepers, defenders)
                .flatMap(List::stream)
                .map(PlayerSeasonTotal::playerApiId)
                .collect(Collectors.toSet());
        Map<Long, List<PlayerStatistic>> rows = playerApiIds.isEmpty() ? Map.of()
                : playerStatisticRepository.findSeasonRows(season, playerApiIds).stream()
                        .collect(Collectors.groupingBy(row -> row.getPlayer().getApiId()));
        TeamKits.Defaults kits = defaultKitsOf(rows);
        ShirtNumbers numbers = shirtNumbers(rows.keySet());
        boolean current = season.isCurrent();
        return new CompetitionLeaders(
                board(scorers, rows, PlayerStatistic::getGoals, kits, numbers, current),
                board(assists, rows, PlayerStatistic::getAssists, kits, numbers, current),
                board(goalkeepers, rows, PlayerStatistic::getCleanSheets, kits, numbers, current),
                board(defenders, rows, PlayerStatistic::getCleanSheets, kits, numbers, current));
    }

    private Optional<Season> seasonOrCurrent(long leagueApiId, Integer seasonYear) {
        return seasonYear == null
                ? seasonRepository.findByLeague_ApiIdAndCurrentTrue(leagueApiId)
                : seasonRepository.findByLeague_ApiIdAndYear(leagueApiId, seasonYear);
    }

    @Override
    public List<PlayerCandidate> competitionPlayers(long leagueApiId, String search, SeasonMarketType market) {
        Optional<Season> previous = pickerHistory.previousOf(leagueApiId);
        List<Long> ranked = previous
                .map(season -> playerStatisticRepository.rankByPreviousSeason(leagueApiId, season.getId(),
                        SearchText.fold(search), positionFor(market), PickerHistory.metricFor(market, season),
                        PICKER_SIZE.max()))
                .orElseGet(() -> pickerRanking(leagueApiId, SearchText.fold(search), market, PICKER_SIZE).stream()
                        .map(PlayerSeasonTotal::playerApiId)
                        .toList());
        Set<Long> playerApiIds = Set.copyOf(ranked);
        Map<Long, List<PlayerStatistic>> rows = seasonRowsByPlayer(leagueApiId, playerApiIds);
        String previousLabel = previous.map(SeasonLabels::of).orElse(null);
        Map<Long, PlayerCandidate.PastFigures> past = previous
                .map(season -> pickerHistory.playerFigures(season, playerApiIds))
                .orElse(Map.of());
        TeamKits.Defaults kits = defaultKitsOf(rows);
        ShirtNumbers numbers = shirtNumbers(playerApiIds);
        return ranked.stream()
                .map(playerApiId -> toCandidate(rows.get(playerApiId), previousLabel, past.get(playerApiId), kits,
                        numbers))
                .filter(Objects::nonNull)
                .toList();
    }


    private TeamKits.Defaults defaultKitsOf(Map<Long, List<PlayerStatistic>> rows) {
        List<PlayerStatistic> all = rows.values().stream().flatMap(List::stream).toList();
        return teamKits.defaultsOf(
                all.stream().map(row -> row.getTeam().getApiId()).collect(Collectors.toSet()),
                all.stream().map(row -> row.getSeason().getYear()).findFirst().orElse(null));
    }

    private ShirtNumbers shirtNumbers(Collection<Long> playerApiIds) {
        if (playerApiIds.isEmpty()) {
            return new ShirtNumbers(Map.of(), Map.of());
        }
        Map<Long, Map<Long, Integer>> squads = new HashMap<>();
        for (SquadMember member : squadMemberRepository.findWithTeamsByPlayerApiIdIn(playerApiIds)) {
            squads.computeIfAbsent(member.getPlayer().getApiId(), key -> new HashMap<>())
                    .put(member.getTeam().getApiId(), member.getShirtNumber());
        }
        Map<Long, Map<Long, Integer>> worn = new HashMap<>();
        for (PlayerLineupNumber row : lineupRepository.findShirtNumbersLatestFirst(playerApiIds)) {
            worn.computeIfAbsent(row.playerApiId(), key -> new HashMap<>())
                    .putIfAbsent(row.teamApiId(), row.shirtNumber());
        }
        return new ShirtNumbers(squads, worn);
    }

    private record ShirtNumbers(Map<Long, Map<Long, Integer>> squads, Map<Long, Map<Long, Integer>> worn) {

        Integer of(Player player, Long teamApiId) {
            Map<Long, Integer> squad = squads.getOrDefault(player.getApiId(), Map.of());
            if (teamApiId == null) {
                if (squad.isEmpty()) {
                    return player.getShirtNumber();
                }
                return squad.size() == 1 ? squad.values().iterator().next() : null;
            }
            Integer squadNumber = squad.get(teamApiId);
            if (squadNumber != null) {
                return squadNumber;
            }
            Integer wornNumber = worn.getOrDefault(player.getApiId(), Map.of()).get(teamApiId);
            if (wornNumber != null) {
                return wornNumber;
            }
            return squad.isEmpty() ? player.getShirtNumber() : null;
        }

        boolean inSquad(long playerApiId, long teamApiId) {
            return squads.getOrDefault(playerApiId, Map.of()).containsKey(teamApiId);
        }
    }

    private static String positionFor(SeasonMarketType market) {
        if (market == SeasonMarketType.MOST_CLEAN_SHEETS_GK) {
            return GOALKEEPER_POSITION;
        }
        if (market == SeasonMarketType.MOST_CLEAN_SHEETS_DEF) {
            return DEFENDER_POSITION;
        }
        return null;
    }

    private List<PlayerSeasonTotal> pickerRanking(long leagueApiId, String search, SeasonMarketType market,
                                                  Limit limit) {
        if (market == null) {
            return playerStatisticRepository.searchPlayers(leagueApiId, search, limit);
        }
        return switch (market) {
            case TOP_SCORER -> playerStatisticRepository.searchByGoals(leagueApiId, search, limit);
            case TOP_ASSISTS -> playerStatisticRepository.searchByAssists(leagueApiId, search, limit);
            case MOST_CLEAN_SHEETS_GK ->
                    playerStatisticRepository.searchByCleanSheets(leagueApiId, GOALKEEPER_POSITION, search, limit);
            case MOST_CLEAN_SHEETS_DEF ->
                    playerStatisticRepository.searchByCleanSheets(leagueApiId, DEFENDER_POSITION, search, limit);
            case COMPETITION_WINNER, RUNNER_UP, WORST_RELEGATED, LEAGUE_PHASE_WINNER, LEAGUE_PHASE_LAST ->
                    throw new IllegalArgumentException(market + " is a team market, so it has no player candidates");
        };
    }

    private Map<Long, List<PlayerStatistic>> seasonRowsByPlayer(long leagueApiId, Set<Long> playerApiIds) {
        if (playerApiIds.isEmpty()) {
            return Map.of();
        }
        return playerStatisticRepository.findCurrentSeasonRows(leagueApiId, playerApiIds).stream()
                .collect(Collectors.groupingBy(row -> row.getPlayer().getApiId()));
    }

    @Override
    public List<TeamCandidate> competitionTeams(long leagueApiId, String search, SeasonMarketType market) {
        Map<Long, Integer> ranks = standingRepository.findCurrentByLeagueApiId(leagueApiId).stream()
                .collect(Collectors.toMap(standing -> standing.getTeam().getApiId(), Standing::getRank,
                        (first, second) -> first));
        Optional<Season> current = seasonRepository.findByLeague_ApiIdAndCurrentTrue(leagueApiId);
        String seasonLabel = current.map(SeasonLabels::of).orElse(null);
        boolean decidedByFinal = current.map(season -> isDecidedByFinal(season.getLeague())).orElse(false);
        Optional<Season> previous = pickerHistory.previousOf(leagueApiId);
        String previousLabel = previous.map(SeasonLabels::of).orElse(null);
        Map<Long, TeamCandidate.PastResult> past = previous.map(pickerHistory::teamResults).orElse(Map.of());
        List<TeamCandidate> teams = teamRepository.searchByCompetition(leagueApiId, SearchText.fold(search)).stream()
                .map(team -> new TeamCandidate(
                        team.getApiId(),
                        team.getName(),
                        team.getCode(),
                        mediaUrls.resolve(team.getLogo()),
                        ranks.get(team.getApiId()),
                        seasonLabel,
                        previousLabel,
                        past.get(team.getApiId())))
                .toList();
        return previous.isPresent() ? PickerHistory.orderTeams(teams, market, decidedByFinal) : teams;
    }

    @Override
    public Map<Long, String> playerNames(long fixtureApiId, Collection<Long> playerApiIds) {
        if (playerApiIds.isEmpty()) {
            return Map.of();
        }
        return playerNames(fixtureRepository.findDetailedByApiId(fixtureApiId)
                .map(fixtureEventRepository::findByFixture)
                .orElseGet(List::of), playerApiIds);
    }

    @Override
    public Map<Long, String> playerNames(Collection<Long> fixtureApiIds, Collection<Long> playerApiIds) {
        if (playerApiIds.isEmpty()) {
            return Map.of();
        }
        return playerNames(fixtureApiIds.isEmpty() ? List.of()
                : fixtureEventRepository.findByFixtureApiIdsAndPlayers(fixtureApiIds, playerApiIds), playerApiIds);
    }

    private Map<Long, String> playerNames(List<FixtureEvent> events, Collection<Long> playerApiIds) {
        Map<Long, String> names = new HashMap<>();
        events.forEach(event -> {
            putName(names, playerApiIds, event.getPlayerApiId(), event.getPlayerName());
            putName(names, playerApiIds, event.getAssistPlayerApiId(), event.getAssistName());
        });
        playerRepository.findByApiIdIn(playerApiIds)
                .forEach(player -> names.put(player.getApiId(), player.getName()));
        return Map.copyOf(names);
    }

    @Override
    public Map<Long, CandidateRef> teamRefs(Collection<Long> teamApiIds) {
        if (teamApiIds.isEmpty()) {
            return Map.of();
        }
        return teamRepository.findByApiIdIn(teamApiIds).stream()
                .collect(Collectors.toMap(
                        Team::getApiId,
                        team -> new CandidateRef(team.getApiId(), team.getName(), mediaUrls.resolve(team.getLogo()), null,
                                null),
                        (first, second) -> first));
    }

    @Override
    public Map<Long, CandidateRef> playerRefs(long leagueApiId, Collection<Long> playerApiIds) {
        if (playerApiIds.isEmpty()) {
            return Map.of();
        }
        Set<Long> ids = Set.copyOf(playerApiIds);
        Map<Long, List<PlayerStatistic>> rows = seasonRowsByPlayer(leagueApiId, ids);
        ShirtNumbers numbers = shirtNumbers(ids);
        TeamKits.Defaults kits = defaultKitsOf(rows);
        return playerRepository.findByApiIdIn(ids).stream()
                .collect(Collectors.toMap(
                        Player::getApiId,
                        player -> {
                            PlayerStatistic primary = displayRow(rows.get(player.getApiId()),
                                    row -> known(row.getGoals()) + known(row.getAssists()), numbers, true);
                            Long teamApiId = primary == null ? null : primary.getTeam().getApiId();
                            return new CandidateRef(player.getApiId(), player.getName(),
                                    personPhoto(player.getPhoto()), numbers.of(player, teamApiId),
                                    teamApiId == null ? null : kits.of(teamApiId, FixtureSide.HOME));
                        },
                        (first, second) -> first));
    }

    @Override
    public PlayerPastSeason playerPastSeason(long leagueApiId, Collection<Long> playerApiIds) {
        return pickerHistory.previousOf(leagueApiId)
                .map(previous -> new PlayerPastSeason(SeasonLabels.of(previous),
                        pickerHistory.playerFigures(previous, playerApiIds)))
                .orElseGet(PlayerPastSeason::none);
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

    private static OffsetDateTime dayStart(LocalDate date, ZoneId zone) {
        return date.atStartOfDay(zone).toOffsetDateTime();
    }

    private static boolean isKnockoutRound(String round) {
        String name = round.toLowerCase(Locale.ROOT);
        return name.contains("final") || name.contains("knockout") || name.contains("round of");
    }

    private CompetitionInfo toCompetitionInfo(League league, Season currentSeason, Season previousSeason,
                                              Map<Long, SeasonTableShape> shapes, Set<Long> withKnockout,
                                              Map<Long, List<RoundTally>> rounds) {
        Long seasonId = currentSeason == null ? null : currentSeason.getId();
        return new CompetitionInfo(
                league.getApiId(),
                league.getName(),
                league.getType(),
                mediaUrls.resolve(league.getLogo()),
                league.getCountryName(),
                mediaUrls.resolve(league.getCountryFlag()),
                currentSeason == null ? null : currentSeason.getYear(),
                SeasonLabels.of(currentSeason),
                seasonId != null && shapes.containsKey(seasonId),
                seasonId != null && withKnockout.contains(seasonId),
                isDecidedByFinal(league),
                currentSeason == null ? null : SeasonProgressCalculator.of(
                        seasonId == null ? List.of() : rounds.getOrDefault(seasonId, List.of()),
                        currentSeason.getStartDate(),
                        currentSeason.getEndDate()),
                previousSeason == null ? null : previousSeason.getYear(),
                previousSeason == null ? null : SeasonLabels.of(previousSeason),
                nationalTeamTournamentApiIds.contains(league.getApiId())
        );
    }

    private static void putName(Map<Long, String> names, Collection<Long> wanted, Long playerApiId, String name) {
        if (playerApiId != null && name != null && wanted.contains(playerApiId)) {
            names.putIfAbsent(playerApiId, name);
        }
    }

    private static FixtureEventInfo toEventInfo(FixtureEvent event) {
        return new FixtureEventInfo(
                event.getMinute(),
                event.getExtraMinute(),
                event.getTeamApiId(),
                event.getPlayerApiId(),
                event.getPlayerName(),
                event.getAssistPlayerApiId(),
                event.getAssistName(),
                event.getType(),
                event.getDetail(),
                event.period()
        );
    }

    private FixtureInfo toFixtureInfo(Fixture fixture) {
        return toFixtureInfo(fixture, displayZone);
    }

    private FixtureInfo toFixtureInfo(Fixture fixture, ZoneId dayZone) {
        boolean live = fixture.getStatus() == FixtureStatus.LIVE;
        return new FixtureInfo(
                fixture.getApiId(),
                fixture.getSeason().getLeague().getApiId(),
                fixture.getSeason().getYear(),
                fixture.getKickoffAt(),
                fixture.getKickoffAt().atZoneSameInstant(dayZone).toLocalDate(),
                fixture.getStatus(),
                fixture.getElapsed(),
                toTeamInfo(fixture.getHomeTeam()),
                toTeamInfo(fixture.getAwayTeam()),
                fixture.getGoalsHome(),
                fixture.getGoalsAway(),
                fixture.getRound(),
                fixture.getPenaltyHome(),
                fixture.getPenaltyAway(),
                EXTRA_TIME_STATUSES.contains(fixture.getApiStatus()),
                live ? fixture.getElapsedExtra() : null,
                live ? LivePeriod.fromProviderStatus(fixture.getApiStatus(), fixture.getElapsed()).orElse(null) : null
        );
    }

    private TeamInfo toTeamInfo(Team team) {
        return new TeamInfo(team.getApiId(), team.getName(), team.getCode(), mediaUrls.resolve(team.getLogo()),
                team.getNational());
    }

    private PlayerCandidate toCandidate(List<PlayerStatistic> rows, String previousLabel,
                                               PlayerCandidate.PastFigures previous, TeamKits.Defaults kits,
                                               ShirtNumbers numbers) {
        PlayerStatistic primary = displayRow(rows, row -> known(row.getGoals()) + known(row.getAssists()), numbers,
                true);
        if (primary == null) {
            return null;
        }
        Player player = primary.getPlayer();
        long teamApiId = primary.getTeam().getApiId();
        return new PlayerCandidate(
                player.getApiId(),
                player.getName(),
                primary.getPosition() != null ? primary.getPosition() : player.getPosition(),
                numbers.of(player, teamApiId),
                personPhoto(player.getPhoto()),
                primary.getTeam().getApiId(),
                totalOrNull(rows, PlayerStatistic::getGoals),
                totalOrNull(rows, PlayerStatistic::getAssists),
                rows.stream().mapToInt(PlayerStatistic::getCleanSheets).sum(),
                SeasonLabels.of(primary.getSeason()),
                previousLabel,
                previous,
                kits.of(teamApiId, FixtureSide.HOME));
    }

    private List<CompetitionLeaders.PlayerLeader> board(List<PlayerSeasonTotal> totals,
                                                               Map<Long, List<PlayerStatistic>> rowsByPlayer,
                                                               Function<PlayerStatistic, Integer> metric,
                                                               TeamKits.Defaults kits,
                                                               ShirtNumbers numbers,
                                                               boolean currentSeason) {
        return totals.stream()
                .map(total -> toLeader(total,
                        displayRow(rowsByPlayer.get(total.playerApiId()), metric, numbers, currentSeason), kits,
                        numbers))
                .filter(Objects::nonNull)
                .toList();
    }

    private CompetitionLeaders.PlayerLeader toLeader(PlayerSeasonTotal total, PlayerStatistic primary,
                                                     TeamKits.Defaults kits, ShirtNumbers numbers) {
        if (primary == null) {
            return null;
        }
        return new CompetitionLeaders.PlayerLeader(
                primary.getPlayer().getApiId(),
                primary.getPlayer().getName(),
                personPhoto(primary.getPlayer().getPhoto()),
                toTeamInfo(primary.getTeam()),
                total.total().intValue(),
                kits.of(primary.getTeam().getApiId(), FixtureSide.HOME),
                numbers.of(primary.getPlayer(), primary.getTeam().getApiId()));
    }

    private static PlayerStatistic displayRow(List<PlayerStatistic> rows, Function<PlayerStatistic, Integer> metric,
                                              ShirtNumbers numbers, boolean currentSeason) {
        if (rows == null || rows.isEmpty()) {
            return null;
        }
        if (!currentSeason) {
            return primaryRow(rows, metric);
        }
        List<PlayerStatistic> currentClub = rows.stream()
                .filter(row -> numbers.inSquad(row.getPlayer().getApiId(), row.getTeam().getApiId()))
                .toList();
        return primaryRow(currentClub.isEmpty() ? rows : currentClub, metric);
    }

    private static PlayerStatistic primaryRow(List<PlayerStatistic> rows, Function<PlayerStatistic, Integer> metric) {
        if (rows == null || rows.isEmpty()) {
            return null;
        }
        return rows.stream()
                .max(Comparator.<PlayerStatistic>comparingInt(row -> known(metric.apply(row)))
                        .thenComparingInt(row -> known(row.getMinutes())))
                .orElse(null);
    }

    private static Integer totalOrNull(List<PlayerStatistic> rows, Function<PlayerStatistic, Integer> metric) {
        List<Integer> reported = rows.stream().map(metric).filter(Objects::nonNull).toList();
        return reported.isEmpty() ? null : reported.stream().mapToInt(Integer::intValue).sum();
    }

    private static int known(Integer value) {
        return value == null ? 0 : value;
    }

    private FixtureStatistics.TeamStatistics toTeamStatistics(Team team, FixtureStatistic row) {
        if (row == null) {
            return new FixtureStatistics.TeamStatistics(toTeamInfo(team), null, null, null, null, null, null,
                    null, null, null, null, null, null, null, null);
        }
        return new FixtureStatistics.TeamStatistics(
                toTeamInfo(team),
                row.getPossession(),
                row.getExpectedGoals(),
                row.getShotsTotal(),
                row.getShotsOnGoal(),
                row.getShotsOffGoal(),
                row.getShotsBlocked(),
                row.getGoalkeeperSaves(),
                row.getCornerKicks(),
                row.getFouls(),
                row.getOffsides(),
                row.getYellowCards(),
                row.getRedCards(),
                row.getPassesTotal(),
                row.getPassesAccurate());
    }

    private FixtureLineups.TeamLineup toTeamLineup(Team team, FixtureLineup lineup,
                                                         Map<Long, PlayerCandidate> seasonNumbers,
                                                         FixtureLineups.Kit kit) {
        if (lineup == null) {
            return new FixtureLineups.TeamLineup(toTeamInfo(team), null, kit, null, List.of(), List.of());
        }
        return new FixtureLineups.TeamLineup(
                toTeamInfo(team),
                lineup.getFormation(),
                kit,
                new FixtureLineups.Coach(lineup.getCoachApiId(), lineup.getCoachName(),
                        personPhoto(lineup.getCoachPhoto())),
                toLineupPlayers(lineup, true, seasonNumbers),
                toLineupPlayers(lineup, false, seasonNumbers));
    }

    private String personPhoto(String url) {
        return personPhotos ? url : null;
    }

    private static List<FixtureLineups.LineupPlayer> toLineupPlayers(FixtureLineup lineup, boolean starter,
                                                                    Map<Long, PlayerCandidate> seasonNumbers) {
        return lineup.getPlayers().stream()
                .filter(player -> player.isStarter() == starter)
                .sorted(Comparator.comparing(FixtureLineupPlayer::getShirtNumber, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(player -> toLineupPlayer(player, seasonNumbers.get(player.getPlayerApiId())))
                .toList();
    }

    private static FixtureLineups.LineupPlayer toLineupPlayer(FixtureLineupPlayer player, PlayerCandidate season) {
        return new FixtureLineups.LineupPlayer(
                player.getPlayerApiId(),
                player.getPlayerName(),
                season == null ? null : season.photo(),
                player.getShirtNumber(),
                player.getPosition(),
                player.getGrid(),
                season == null ? null : season.seasonGoals(),
                season == null ? null : season.seasonAssists(),
                season == null ? null : season.seasonCleanSheets());
    }

    private static QualificationZone zoneOf(Standing standing, boolean leaguePhase, boolean groupStage) {
        if (leaguePhase) {
            return QualificationZone.fromLeaguePhaseDescription(standing.getDescription());
        }
        return groupStage ? QualificationZone.fromGroupDescription(standing.getDescription()) : standing.getZone();
    }

    private StandingRow toStandingRow(Standing standing, QualificationZone zone) {
        return new StandingRow(
                standing.getRank(),
                toTeamInfo(standing.getTeam()),
                standing.getGroupLabel(),
                standing.getPlayed(),
                standing.getWin(),
                standing.getDraw(),
                standing.getLose(),
                standing.getGoalsFor(),
                standing.getGoalsAgainst(),
                standing.getGoalsDiff(),
                standing.getPoints(),
                standing.getForm(),
                zone,
                standing.getDescription()
        );
    }

    private Map<Long, Long> toCountMap(List<PlayerEventCount> counts) {
        return counts.stream()
                .collect(Collectors.toMap(PlayerEventCount::playerApiId, PlayerEventCount::total, Long::sum));
    }

    private Map<Long, Integer> toCleanSheetMap(List<PlayerCleanSheetCount> counts) {
        return counts.stream()
                .collect(Collectors.toMap(PlayerCleanSheetCount::playerApiId, PlayerCleanSheetCount::cleanSheets, Integer::sum));
    }
}
