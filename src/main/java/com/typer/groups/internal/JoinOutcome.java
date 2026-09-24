package com.typer.groups.internal;

import java.util.UUID;

public record JoinOutcome(UUID groupId, boolean alreadyMember) {
}
