package com.typer.notifications;

import java.util.Collection;

public interface NotificationsApi {

    void send(Collection<PushMessage> messages);
}
