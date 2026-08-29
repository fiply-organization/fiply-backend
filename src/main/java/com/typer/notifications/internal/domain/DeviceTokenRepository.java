package com.typer.notifications.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, Long> {

    Optional<DeviceToken> findByToken(String token);

    List<DeviceToken> findByUserIdIn(Collection<UUID> userIds);

    void deleteByToken(String token);

    int deleteByTokenIn(Collection<String> tokens);

    void deleteByUserId(UUID userId);
}
