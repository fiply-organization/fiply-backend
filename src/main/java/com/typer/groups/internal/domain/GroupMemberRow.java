package com.typer.groups.internal.domain;

import java.util.UUID;

public record GroupMemberRow(UUID groupId, UUID userId) {
}
