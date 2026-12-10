package com.fiply.ranks.internal;

import com.fiply.shared.CompetitionCalendar;
import com.fiply.shared.CompetitionCalendar.SeasonSpan;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
class RankCalendar {

    static final int FIRST_YEAR_OF_ACTS = 2027;
    private static final Duration ACT_TWO_START_CACHE = Duration.ofHours(1);

    private final CompetitionCalendar competitionCalendar;
    private final RankProperties properties;
    private final Clock clock;
    private final ZoneId zone;
    private final Map<Integer, CachedStart> actTwoStarts = new ConcurrentHashMap<>();

    RankCalendar(CompetitionCalendar competitionCalendar, RankProperties properties, Clock clock) {
        this.competitionCalendar = competitionCalendar;
        this.properties = properties;
        this.clock = clock;
        this.zone = ZoneId.of(properties.season().zone());
    }

    ZoneId zone() {
        return zone;
    }

    LocalDate today() {
        return LocalDate.now(clock.withZone(zone));
    }

    Instant startOf(RankSeason season) {
        return season.startsOn().atStartOfDay(zone).toInstant();
    }

    Instant endOf(RankSeason season) {
        return season.endsExclusive().atStartOfDay(zone).toInstant();
    }

    RankSeason spring(int year) {
        LocalDate end = year < FIRST_YEAR_OF_ACTS
                ? LocalDate.of(year, Month.JULY, 1)
                : properties.season().actOneEnd().atYear(year).plusDays(1);
        return new RankSeason(RankSeason.Kind.SPRING, year, LocalDate.of(year, Month.JANUARY, 1), end);
    }

    RankSeason autumn(int year) {
        if (year < FIRST_YEAR_OF_ACTS) {
            return new RankSeason(RankSeason.Kind.AUTUMN, year, LocalDate.of(year, Month.AUGUST, 1),
                    LocalDate.of(year + 1, Month.JANUARY, 1));
        }
        return new RankSeason(RankSeason.Kind.AUTUMN, year, actTwoStart(year),
                properties.season().actTwoEnd().atYear(year).plusDays(1));
    }

    Optional<RankSeason> seasonOn(LocalDate day) {
        RankSeason latest = latestStarted(day);
        return latest.contains(day) ? Optional.of(latest) : Optional.empty();
    }

    RankSeason latestStarted(LocalDate day) {
        RankSeason spring = spring(day.getYear());
        if (spring.contains(day)) {
            return spring;
        }
        RankSeason autumn = autumn(day.getYear());
        return day.isBefore(autumn.startsOn()) ? spring : autumn;
    }

    RankSeason previous(RankSeason season) {
        return season.kind() == RankSeason.Kind.AUTUMN ? spring(season.year()) : autumn(season.year() - 1);
    }

    LocalDate nextStart(LocalDate day) {
        RankSeason latest = latestStarted(day);
        return latest.kind() == RankSeason.Kind.SPRING
                ? autumn(latest.year()).startsOn()
                : LocalDate.of(latest.year() + 1, Month.JANUARY, 1);
    }

    List<RankSeason> openSeasons(LocalDate today, Set<String> frozenKeys) {
        List<RankSeason> open = new ArrayList<>();
        RankSeason latest = latestStarted(today);
        boolean running = latest.contains(today);
        if (running) {
            open.add(latest);
        }
        RankSeason previous = running ? previous(latest) : latest;
        if (!graceOver(previous, today) && !frozenKeys.contains(previous.key())) {
            open.add(previous);
        }
        return List.copyOf(open);
    }

    boolean graceOver(RankSeason season, LocalDate today) {
        return !today.isBefore(season.endsExclusive().plusDays(properties.season().freezeGrace().toDays()));
    }

    private LocalDate actTwoStart(int year) {
        Instant now = clock.instant();
        CachedStart cached = actTwoStarts.get(year);
        if (cached != null && cached.computedAt().plus(ACT_TWO_START_CACHE).isAfter(now)) {
            return cached.startsOn();
        }
        LocalDate start = computeActTwoStart(year);
        actTwoStarts.put(year, new CachedStart(start, now));
        return start;
    }

    private LocalDate computeActTwoStart(int year) {
        RankProperties.Season season = properties.season();
        LocalDate earliest = season.actOneEnd().atYear(year).plusDays(1);
        LocalDate lastDay = season.actTwoEnd().atYear(year);
        return competitionCalendar.spansOverlapping(List.of(season.actTwoLeagueId()), earliest, lastDay).stream()
                .filter(span -> span.seasonYear() == year)
                .map(SeasonSpan::startsOn)
                .filter(start -> !start.isBefore(earliest) && start.isBefore(lastDay))
                .min(LocalDate::compareTo)
                .orElseGet(() -> season.actTwoFallback().atYear(year));
    }

    private record CachedStart(LocalDate startsOn, Instant computedAt) {
    }
}
