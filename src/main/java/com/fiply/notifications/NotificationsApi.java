package com.fiply.notifications;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

public interface NotificationsApi {

    void send(Collection<PushMessage> messages);

    Set<UUID> reachable(PushCategory category, int pushTexts);
}
