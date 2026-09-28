package com.typer.groups.internal;

import com.typer.groups.internal.domain.Group;
import com.typer.groups.internal.domain.GroupLeague;
import com.typer.groups.internal.domain.GroupLeagueRepository;
import com.typer.groups.internal.domain.GroupMemberRepository;
import com.typer.groups.internal.domain.GroupSeasonMember;
import com.typer.groups.internal.domain.GroupSeasonMemberRepository;
import com.typer.shared.CompetitionCalendar;
import com.typer.shared.CompetitionCalendar.Phase;
import com.typer.shared.CompetitionCalendar.SeasonFacts;
import com.typer.shared.game.CompetitionSeason;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
class GroupSeasons {

    private final GroupLeagueRepository leagueRepository;
    private final GroupMemberRepository memberRepository;
    private final GroupSeasonMemberRepository seasonMemberRepository;
    private final CompetitionCalendar competitionCalendar;
    private final Clock clock;

    List<GroupLeague> activeSeasonsAfterFreezing(Group group) {
        List<GroupLeague> active = leagueRepository.findByGroupAndFinishedAtIsNull(group);
        Map<CompetitionSeason, SeasonFacts> facts = competitionCalendar.facts(seasonsOf(active));
        freeze(active, facts);
        return active.stream().filter(season -> !season.isFinished()).toList();
    }

    Map<CompetitionSeason, SeasonFacts> facts(List<GroupLeague> seasons) {
        return competitionCalendar.facts(seasonsOf(seasons));
    }

    @Transactional
    public int freezeEveryFinishedSeason() {
        List<GroupLeague> active = leagueRepository.findByFinishedAtIsNull();
        if (active.isEmpty()) {
            return 0;
        }
        return freeze(active, competitionCalendar.facts(seasonsOf(active)));
    }

    private int freeze(List<GroupLeague> active, Map<CompetitionSeason, SeasonFacts> facts) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        int frozen = 0;
        for (GroupLeague season : active) {
            SeasonFacts seasonFacts = facts.get(season.season());
            if (seasonFacts == null || seasonFacts.phase() != Phase.FINISHED) {
                continue;
            }
            memberRepository.findByGroup(season.getGroup())
                    .forEach(member -> seasonMemberRepository.save(GroupSeasonMember.of(season, member.getUserId())));
            season.finish(now);
            frozen++;
            log.info("Season {}/{} of group {} ended, its final standing is frozen",
                    season.getLeagueApiId(), season.getSeasonYear(), season.getGroup().getId());
        }
        return frozen;
    }

    private static Set<CompetitionSeason> seasonsOf(List<GroupLeague> seasons) {
        return seasons.stream().map(GroupLeague::season).collect(Collectors.toSet());
    }
}
