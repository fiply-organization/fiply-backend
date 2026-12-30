package com.fiply.achievements.internal.adapter;

import com.fiply.achievements.internal.BadgeService;
import com.fiply.shared.PersonalDataContributor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
class BadgesPersonalData implements PersonalDataContributor {

    private final BadgeService badgeService;

    @Override
    public PersonalDataSection exportFor(UUID userId) {
        return new PersonalDataSection("badges", badgeService.earnedBy(userId));
    }
}
