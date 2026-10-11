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

    private static final Duration SPRING_END_CACHE = Duration.ofHours(1);

    private final CompetitionCalendar competitionCalendar;
    private final RankProperties properties;
    private final Clock clock;
    private final ZoneId zone;
    private final Map<Integer, CachedEnd> springEnds = new ConcurrentHashMap<>();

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

    RankSeason autumn(int year) {
        return new RankSeason(RankSeason.Kind.AUTUMN, year, LocalDate.of(year, Month.AUGUST, 1),
                LocalDate.of(year + 1, Month.JANUARY, 1));
    }

    RankSeason spring(int year) {
        return new RankSeason(RankSeason.Kind.SPRING, year, LocalDate.of(year, Month.JANUARY, 1), springEnd(year));
    }

    Optional<RankSeason> seasonOn(LocalDate day) {
        if (day.getMonthValue() >= Month.AUGUST.getValue()) {
            return Optional.of(autumn(day.getYear()));
        }
        RankSeason spring = spring(day.getYear());
        return spring.contains(day) ? Optional.of(spring) : Optional.empty();
    }

    RankSeason latestStarted(LocalDate day) {
        return seasonOn(day).orElseGet(() -> spring(day.getYear()));
    }

    RankSeason previous(RankSeason season) {
        return season.kind() == RankSeason.Kind.AUTUMN ? spring(season.year()) : autumn(season.year() - 1);
    }

    LocalDate nextStart(LocalDate day) {
        Optional<RankSeason> current = seasonOn(day);
        if (current.isPresent() && current.get().kind() == RankSeason.Kind.AUTUMN) {
            return LocalDate.of(day.getYear() + 1, Month.JANUARY, 1);
        }
        return LocalDate.of(day.getYear(), Month.AUGUST, 1);
    }

    List<RankSeason> openSeasons(LocalDate today, Set<String> frozenKeys) {
        List<RankSeason> open = new ArrayList<>();
        Optional<RankSeason> current = seasonOn(today);
        current.ifPresent(open::add);
        RankSeason previous = current.map(this::previous).orElseGet(() -> spring(today.getYear()));
        boolean withinGrace = today.isBefore(previous.endsExclusive().plusDays(properties.season().freezeGrace().toDays()));
        if (withinGrace && !frozenKeys.contains(previous.key())) {
            open.add(previous);
        }
        return List.copyOf(open);
    }

    boolean graceOver(RankSeason season, LocalDate today) {
        return !today.isBefore(season.endsExclusive().plusDays(properties.season().freezeGrace().toDays()));
    }

    private LocalDate springEnd(int year) {
        Instant now = clock.instant();
        CachedEnd cached = springEnds.get(year);
        if (cached != null && cached.computedAt().plus(SPRING_END_CACHE).isAfter(now)) {
            return cached.endsExclusive();
        }
        LocalDate end = computeSpringEnd(year);
        springEnds.put(year, new CachedEnd(end, now));
        return end;
    }

    private LocalDate computeSpringEnd(int year) {
        LocalDate regularEnd = LocalDate.of(year, Month.JULY, 1);
        LocalDate limit = LocalDate.of(year, Month.AUGUST, 1);
        List<Long> extending = properties.season().extendingLeagueIds();
        if (extending == null || extending.isEmpty()) {
            return regularEnd;
        }
        LocalDate end = regularEnd;
        for (SeasonSpan span : competitionCalendar.spansOverlapping(extending, LocalDate.of(year, Month.JUNE, 1),
                limit.minusDays(1))) {
            boolean runsIntoJuly = !span.startsOn().isAfter(regularEnd.minusDays(1))
                    && !span.lastDay().isBefore(regularEnd);
            if (runsIntoJuly && span.lastDay().plusDays(1).isAfter(end)) {
                end = span.lastDay().plusDays(1);
            }
        }
        return end.isAfter(limit) ? limit : end;
    }

    private record CachedEnd(LocalDate endsExclusive, Instant computedAt) {
    }
}
