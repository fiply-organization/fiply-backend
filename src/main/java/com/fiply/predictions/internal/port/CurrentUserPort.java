package com.fiply.predictions.internal.port;

import java.util.Optional;
import java.util.UUID;

public interface CurrentUserPort {

    UUID currentUserId();

    default Optional<UUID> signedInUserId() {
        try {
            return Optional.of(currentUserId());
        } catch (IllegalStateException e) {
            return Optional.empty();
        }
    }
}
