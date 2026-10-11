package com.fiply.ranks.internal.adapter;

import com.fiply.ranks.internal.RankService;
import com.fiply.shared.PersonalDataContributor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
class RanksPersonalData implements PersonalDataContributor {

    private final RankService rankService;

    @Override
    public PersonalDataSection exportFor(UUID userId) {
        return new PersonalDataSection("rank", rankService.personalRecord(userId));
    }
}
