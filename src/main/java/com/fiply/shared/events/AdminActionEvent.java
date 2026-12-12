package com.fiply.shared.events;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminActionEvent(UUID id, UUID adminId, String action, String targetType, String targetId,
                               String detail, OffsetDateTime at) {

    public static AdminActionEvent of(UUID adminId, String action, String targetType, Object targetId,
                                      String detail, OffsetDateTime at) {
        return new AdminActionEvent(UUID.randomUUID(), adminId, action, targetType, String.valueOf(targetId),
                detail, at);
    }
}
