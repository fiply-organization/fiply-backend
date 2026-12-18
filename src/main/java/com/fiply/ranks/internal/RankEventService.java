package com.fiply.ranks.internal;

import com.fiply.ranks.internal.domain.RankEvent;
import com.fiply.ranks.internal.domain.RankEventRepository;
import com.fiply.ranks.internal.port.CurrentUserPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Month;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RankEventService {

    private final RankEventRepository repository;
    private final CurrentUserPort currentUserPort;
    private final RankCalendar calendar;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<RankEventView> myUnseen(String sport) {
        return repository.findByUserIdAndSportAndSeenAtIsNullOrderByOccurredAtAscIdAsc(currentUserPort.currentUserId(),
                        RankSport.require(sport)).stream()
                .map(this::view)
                .toList();
    }

    @Transactional
    public void markSeen(long upTo) {
        repository.markSeen(currentUserPort.currentUserId(), upTo, OffsetDateTime.now(clock));
    }

    @Transactional(readOnly = true)
    List<RankEventView> allOf(UUID userId) {
        return repository.findByUserIdOrderByOccurredAtAscIdAsc(userId).stream().map(this::view).toList();
    }

    private RankEventView view(RankEvent event) {
        String[] key = event.getSeasonKey().split("-", 2);
        int year = Integer.parseInt(key[0]);
        RankSeason.Kind kind = RankSeason.Kind.valueOf(key[1]);
        LocalDate nextStartsOn = switch (event.getKind()) {
            case ACT_ENDED -> calendar.autumn(year).startsOn();
            case SEASON_ENDED -> LocalDate.of(year + 1, Month.JANUARY, 1);
            case FIRST_RANK, PROMOTED, DEMOTED -> null;
        };
        return new RankEventView(event.getId(), event.getKind(), RankSport.idOf(event.getSport()),
                event.getSeasonKey(), year, kind == RankSeason.Kind.SPRING ? 1 : 2, event.getPreviousTier(),
                event.getTier(), event.getPreviousProgress(), event.getProgress(), event.getOccurredAt(),
                nextStartsOn);
    }
}
