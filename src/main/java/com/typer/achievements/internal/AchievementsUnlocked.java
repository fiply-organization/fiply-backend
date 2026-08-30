package com.typer.achievements.internal;

import java.util.List;
import java.util.UUID;

record AchievementsUnlocked(UUID userId, List<Achievement> codes) {
}
