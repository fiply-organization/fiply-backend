package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.dto.fixture.FixtureEventDto;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureEvent;
import com.fiply.football.internal.domain.FixtureEventRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.LeagueRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamRepository;
import com.fiply.football.internal.mapper.FixtureEventMapper;
import com.fiply.football.internal.mapper.FixtureMapper;
import com.fiply.shared.events.FixtureCancelledEvent;
import com.fiply.shared.events.FixtureFinishedEvent;
import com.fiply.shared.events.FixtureKickedOffEvent;
import com.fiply.shared.events.FixturePostponedEvent;
import com.fiply.shared.events.FixtureReopenedEvent;
import com.fiply.shared.events.FixtureRescheduledEvent;
import com.fiply.shared.events.FixtureScoreChangedEvent;
import com.fiply.shared.events.FixtureResultCorrectedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
class FixtureSyncWriter {

    private final FixtureRepository fixtureRepository;
    private final FixtureEventRepository fixtureEventRepository;
    private final LeagueRepository leagueRepository;
    private final SeasonRepository seasonRepository;
    private final TeamRepository teamRepository;
    private final FixtureMapper fixtureMapper;
    private final FixtureEventMapper fixtureEventMapper;
    private final ResultSignatureCalculator signatureCalculator;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Transactional
    public void upsertFixture(FixtureDto dto) {
        resolveFixture(dto).ifPresent(fixture -> {
            Integer goalsHomeBefore = fixture.getGoalsHome();
            Integer goalsAwayBefore = fixture.getGoalsAway();
            OffsetDateTime kickoffBefore = fixture.getKickoffAt();
            FixtureStatus statusBefore = fixture.getStatus();
            fixtureMapper.update(fixture, dto);
            refreshLiveEvents(fixture, dto.events());
            if (kickedOff(statusBefore, fixture.getStatus())) {
                eventPublisher.publishEvent(new FixtureKickedOffEvent(fixture.getApiId(), Instant.now(clock)));
            }
            if (goalWasScored(goalsHomeBefore, goalsAwayBefore, fixture.getGoalsHome(), fixture.getGoalsAway())) {
                eventPublisher.publishEvent(new FixtureScoreChangedEvent(fixture.getApiId(), Instant.now(clock)));
            }
            if (kickoffMoved(kickoffBefore, fixture.getKickoffAt())) {
                eventPublisher.publishEvent(new FixtureRescheduledEvent(fixture.getApiId(), Instant.now(clock)));
                log.info("Fixture apiId={} moved from {} to {}",
                        fixture.getApiId(), kickoffBefore, fixture.getKickoffAt());
            }
            announcePostponement(fixture, statusBefore);
        });
    }

    @Transactional
    public void upsertSchedule(FixtureDto dto) {
        resolveFixture(dto).ifPresent(fixture -> {
            if (fixture.finishAnnounced()) {
                return;
            }
            OffsetDateTime kickoffBefore = fixture.getKickoffAt();
            FixtureStatus statusBefore = fixture.getStatus();
            fixtureMapper.update(fixture, dto);
            if (kickoffMoved(kickoffBefore, fixture.getKickoffAt())) {
                eventPublisher.publishEvent(new FixtureRescheduledEvent(fixture.getApiId(), Instant.now(clock)));
                log.info("Fixture apiId={} moved from {} to {}",
                        fixture.getApiId(), kickoffBefore, fixture.getKickoffAt());
            }
            announcePostponement(fixture, statusBefore);
        });
    }

    private void refreshLiveEvents(Fixture fixture, List<FixtureEventDto> eventDtos) {
        if (eventDtos == null || fixture.finishAnnounced()) {
            return;
        }
        List<FixtureEvent> incoming = new ArrayList<>();
        for (FixtureEventDto eventDto : eventDtos) {
            fixtureEventMapper.toEntity(eventDto, fixture).ifPresent(incoming::add);
        }
        List<FixtureEvent> stored = fixtureEventRepository.findByFixture(fixture);
        if (sameEvents(stored, incoming)) {
            return;
        }
        fixtureEventRepository.deleteByFixture(fixture);
        fixtureEventRepository.saveAll(incoming);
    }

    private static boolean sameEvents(List<FixtureEvent> stored, List<FixtureEvent> incoming) {
        return stored.stream().map(EventKey::of).toList().equals(incoming.stream().map(EventKey::of).toList());
    }

    private record EventKey(Integer minute, Integer extraMinute, Long teamApiId, Long playerApiId, String playerName,
                            Long assistPlayerApiId, String assistName, String type, String detail, String comments) {

        static EventKey of(FixtureEvent event) {
            return new EventKey(event.getMinute(), event.getExtraMinute(), event.getTeamApiId(),
                    event.getPlayerApiId(), event.getPlayerName(), event.getAssistPlayerApiId(),
                    event.getAssistName(), event.getType(), event.getDetail(), event.getComments());
        }
    }

    private void announcePostponement(Fixture fixture, FixtureStatus before) {
        FixtureStatus after = fixture.getStatus();
        if (before != FixtureStatus.POSTPONED && after == FixtureStatus.POSTPONED) {
            eventPublisher.publishEvent(new FixturePostponedEvent(fixture.getApiId(), Instant.now(clock)));
            log.info("Fixture apiId={} postponed, its bets are on hold", fixture.getApiId());
        } else if (before == FixtureStatus.POSTPONED && after == FixtureStatus.UPCOMING) {
            eventPublisher.publishEvent(new FixtureReopenedEvent(fixture.getApiId(), Instant.now(clock)));
            log.info("Fixture apiId={} is back on the calendar for {}, betting starts afresh",
                    fixture.getApiId(), fixture.getKickoffAt());
        }
    }

    private static boolean kickedOff(FixtureStatus before, FixtureStatus after) {
        return after == FixtureStatus.LIVE
                && (before == FixtureStatus.UPCOMING || before == FixtureStatus.POSTPONED);
    }

    private static boolean kickoffMoved(OffsetDateTime before, OffsetDateTime after) {
        return before != null && after != null && !before.isEqual(after);
    }

    private static boolean goalWasScored(Integer homeBefore, Integer awayBefore,
                                         Integer homeAfter, Integer awayAfter) {
        return total(homeAfter, awayAfter) > total(homeBefore, awayBefore);
    }

    private static int total(Integer home, Integer away) {
        return (home == null ? 0 : home) + (away == null ? 0 : away);
    }

    @Transactional
    public void applyFinished(FixtureDto dto, List<FixtureEventDto> eventDtos, OffsetDateTime announcedAt) {
        Optional<Fixture> resolved = resolveFixture(dto);
        if (resolved.isEmpty()) {
            return;
        }
        Fixture fixture = resolved.get();
        fixtureMapper.update(fixture, dto);
        fixtureEventRepository.deleteByFixture(fixture);
        List<FixtureEvent> events = new ArrayList<>();
        for (FixtureEventDto eventDto : eventDtos) {
            fixtureEventMapper.toEntity(eventDto, fixture).ifPresent(events::add);
        }
        fixtureEventRepository.saveAll(events);

        Integer goalsHome = fixture.getFulltimeHome() != null ? fixture.getFulltimeHome() : fixture.getGoalsHome();
        Integer goalsAway = fixture.getFulltimeAway() != null ? fixture.getFulltimeAway() : fixture.getGoalsAway();
        String signature = signatureCalculator.compute(goalsHome, goalsAway, events);

        if (!fixture.finishAnnounced()) {
            fixture.announceFinished(signature, announcedAt);
            eventPublisher.publishEvent(new FixtureFinishedEvent(fixture.getApiId(), Instant.now(clock)));
            log.info("Fixture apiId={} finished, result announced", fixture.getApiId());
        } else if (!signature.equals(fixture.getResultSignature())) {
            fixture.applyCorrectedSignature(signature);
            eventPublisher.publishEvent(new FixtureResultCorrectedEvent(fixture.getApiId(), Instant.now(clock)));
            log.info("Fixture apiId={} result corrected after announcement", fixture.getApiId());
        }
    }

    @Transactional
    public void voidAbandoned(long fixtureApiId) {
        fixtureRepository.findByApiId(fixtureApiId)
                .filter(fixture -> fixture.getStatus() == FixtureStatus.ABANDONED)
                .ifPresent(fixture -> {
                    fixture.stopWaitingForTheRestOfTheMatch();
                    eventPublisher.publishEvent(new FixtureCancelledEvent(fixture.getApiId(), Instant.now(clock)));
                    log.info("Fixture apiId={} stayed abandoned past the grace period, its bets are void",
                            fixture.getApiId());
                });
    }

    @Transactional
    public void applyCancelled(FixtureDto dto) {
        Optional<Fixture> resolved = resolveFixture(dto);
        if (resolved.isEmpty()) {
            return;
        }
        Fixture fixture = resolved.get();
        boolean alreadyCancelled = fixture.getStatus() == FixtureStatus.CANCELLED;
        fixtureMapper.update(fixture, dto);
        if (!alreadyCancelled) {
            eventPublisher.publishEvent(new FixtureCancelledEvent(fixture.getApiId(), Instant.now(clock)));
            log.info("Fixture apiId={} cancelled", fixture.getApiId());
        }
    }

    @Transactional
    public boolean recordPastFixture(FixtureDto dto) {
        Long apiId = dto.fixture() != null ? dto.fixture().id() : null;
        if (apiId == null || dto.fixture().status() == null
                || FixtureStatus.parse(dto.fixture().status().shortStatus()).orElse(null) != FixtureStatus.FINISHED
                || fixtureRepository.findByApiId(apiId).isPresent()) {
            return false;
        }
        if (dto.teams() != null) {
            ensureTeam(dto.teams().home());
            ensureTeam(dto.teams().away());
        }
        Optional<Fixture> created = createFixture(dto, apiId);
        created.ifPresent(fixture -> {
            Integer goalsHome = fixture.getFulltimeHome() != null ? fixture.getFulltimeHome() : fixture.getGoalsHome();
            Integer goalsAway = fixture.getFulltimeAway() != null ? fixture.getFulltimeAway() : fixture.getGoalsAway();
            fixture.announceFinished(signatureCalculator.compute(goalsHome, goalsAway, List.of()), fixture.getKickoffAt());
        });
        return created.isPresent();
    }

    private void ensureTeam(FixtureDto.Team team) {
        if (team == null || team.id() == null || team.name() == null || teamRepository.findByApiId(team.id()).isPresent()) {
            return;
        }
        teamRepository.save(Team.fromApi(team.id(), team.name(), null, team.logo(), null));
    }

    @Transactional
    public void fillMissingEvents(long fixtureApiId, List<FixtureEventDto> eventDtos) {
        fixtureRepository.findByApiId(fixtureApiId)
                .filter(fixture -> fixtureEventRepository.findByFixture(fixture).isEmpty())
                .ifPresent(fixture -> {
                    List<FixtureEvent> events = new ArrayList<>();
                    for (FixtureEventDto eventDto : eventDtos) {
                        fixtureEventMapper.toEntity(eventDto, fixture).ifPresent(events::add);
                    }
                    fixtureEventRepository.saveAll(events);
                });
    }

    private Optional<Fixture> resolveFixture(FixtureDto dto) {
        Long apiId = dto.fixture() != null ? dto.fixture().id() : null;
        if (apiId == null) {
            return Optional.empty();
        }
        Optional<Fixture> existing = fixtureRepository.findByApiId(apiId);
        if (existing.isPresent()) {
            return existing;
        }
        return createFixture(dto, apiId);
    }

    private Optional<Fixture> createFixture(FixtureDto dto, Long apiId) {
        if (dto.league() == null || dto.league().id() == null || dto.league().season() == null
                || dto.teams() == null || dto.teams().home() == null || dto.teams().away() == null) {
            log.warn("Skipping fixture apiId={} with incomplete payload", apiId);
            return Optional.empty();
        }
        Optional<League> league = leagueRepository.findByApiId(dto.league().id());
        if (league.isEmpty()) {
            log.warn("Skipping fixture apiId={} for unknown league apiId={}", apiId, dto.league().id());
            return Optional.empty();
        }
        Optional<Season> season = seasonRepository.findByLeagueAndYear(league.get(), dto.league().season());
        Optional<Team> home = teamRepository.findByApiId(dto.teams().home().id());
        Optional<Team> away = teamRepository.findByApiId(dto.teams().away().id());
        if (season.isEmpty() || home.isEmpty() || away.isEmpty()) {
            log.warn("Skipping fixture apiId={}, missing season or teams", apiId);
            return Optional.empty();
        }
        return Optional.of(fixtureRepository.save(
                fixtureMapper.toEntity(dto, season.get(), home.get(), away.get())));
    }
}
