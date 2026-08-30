package com.typer.ranks.internal.adapter;

import com.typer.ranks.internal.RankHistoryEntry;
import com.typer.ranks.internal.RankService;
import com.typer.ranks.internal.RankView;
import com.typer.shared.PersonalDataContributor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class RanksPersonalData implements PersonalDataContributor {

    private final RankService rankService;

    @Override
    public PersonalDataSection exportFor(UUID userId) {
        return new PersonalDataSection("rank", new Standing(
                rankService.rankOf(userId),
                rankService.historyOf(userId)));
    }

    private record Standing(RankView current, List<RankHistoryEntry> history) {
    }
}
