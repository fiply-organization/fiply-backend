package com.typer.achievements.internal.adapter;

import com.typer.achievements.internal.AchievementService;
import com.typer.achievements.internal.AchievementView;
import com.typer.shared.PersonalDataContributor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class AchievementsPersonalData implements PersonalDataContributor {

    private final AchievementService achievementService;

    @Override
    public PersonalDataSection exportFor(UUID userId) {
        List<Unlocked> unlocked = achievementService.of(userId).stream()
                .filter(AchievementView::unlocked)
                .map(view -> new Unlocked(view.code().name(), view.unlockedAt()))
                .toList();
        return new PersonalDataSection("achievements", unlocked);
    }

    private record Unlocked(String code, OffsetDateTime unlockedAt) {
    }
}
