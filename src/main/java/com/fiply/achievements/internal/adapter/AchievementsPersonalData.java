package com.fiply.achievements.internal.adapter;

import com.fiply.achievements.internal.AchievementService;
import com.fiply.shared.PersonalDataContributor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
class AchievementsPersonalData implements PersonalDataContributor {

    private final AchievementService achievementService;

    @Override
    public PersonalDataSection exportFor(UUID userId) {
        return new PersonalDataSection("achievements", achievementService.storedOf(userId));
    }
}
