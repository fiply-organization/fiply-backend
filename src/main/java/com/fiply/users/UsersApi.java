package com.fiply.users;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface UsersApi {

    List<UserRef> findByIds(Collection<UUID> userIds);

    boolean isActive(UUID userId);

    boolean hasChosenNickname(UUID userId);

    Optional<UUID> findPlayerByLogin(String login);

    Set<UUID> demoPlayerIds();

    Set<UUID> findPlayersCreatedBefore(OffsetDateTime createdBefore, Collection<UUID> among);

    Set<UUID> findAccountsCreatedBetween(OffsetDateTime from, OffsetDateTime until);
}
