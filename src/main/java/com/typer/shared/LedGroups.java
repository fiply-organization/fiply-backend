package com.typer.shared;

import java.util.List;
import java.util.UUID;

public interface LedGroups {

    List<LedGroup> ledWithOthers(UUID userId);

    record LedGroup(UUID id, String name) {
    }
}
