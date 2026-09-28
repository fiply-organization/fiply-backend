package com.typer.predictions.internal.domain;

import java.util.UUID;

public record UserTally(UUID userId, Long points, Long possible) {
}
