package com.fiply.groups;

import com.fiply.shared.game.CompetitionSeason;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public record GroupStandingScope(Set<UUID> members, List<CompetitionSeason> seasons, boolean finished) {
}
