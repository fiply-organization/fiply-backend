package com.fiply.notifications;

import java.util.Collection;

public interface NotificationsApi {

    void send(Collection<PushMessage> messages);
}
