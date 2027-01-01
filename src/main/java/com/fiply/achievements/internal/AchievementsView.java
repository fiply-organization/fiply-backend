package com.fiply.achievements.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Every achievement in the game with my progress")
public record AchievementsView(List<AchievementView> achievements) {
}
