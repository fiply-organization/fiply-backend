package com.fiply.users;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface UsersApi {

    List<UserRef> findByIds(Collection<UUID> userIds);

    boolean isActive(UUID userId);

    boolean hasChosenNickname(UUID userId);
}
