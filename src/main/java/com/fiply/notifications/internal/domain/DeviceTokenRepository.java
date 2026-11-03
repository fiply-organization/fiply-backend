package com.fiply.notifications.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, Long> {

    Optional<DeviceToken> findByToken(String token);

    List<DeviceToken> findByUserIdIn(Collection<UUID> userIds);

    @Modifying
    @Query("delete from DeviceToken device where device.token in :tokens")
    int deleteByTokenIn(@Param("tokens") Collection<String> tokens);

    void deleteByUserId(UUID userId);
}
