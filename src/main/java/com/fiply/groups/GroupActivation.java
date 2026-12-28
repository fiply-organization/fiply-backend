package com.fiply.groups;

import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

public record GroupActivation(Set<UUID> members, Set<UUID> inviters, @Nullable OffsetDateTime invitersCountedFrom) {
}
