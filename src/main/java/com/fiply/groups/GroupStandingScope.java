package com.fiply.groups;

import com.fiply.shared.game.CountedSeason;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public record GroupStandingScope(Set<UUID> members, List<CountedSeason> seasons, boolean finished) {
}
