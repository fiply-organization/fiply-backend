package com.fiply.users.internal.domain;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshToken> findLockedById(UUID id);

    List<RefreshToken> findByUserIdAndRevokedAtIsNull(UUID userId);

    @Query(value = "select 1 from users where id = :userId for update", nativeQuery = true)
    List<Integer> lockOwner(@Param("userId") UUID userId);

    @Query(value = "select u.status from users u join refresh_tokens t on t.user_id = u.id "
            + "where t.token_hash = :tokenHash for update of u", nativeQuery = true)
    List<String> lockOwnerOfToken(@Param("tokenHash") String tokenHash);

    @Modifying
    @Query("delete from RefreshToken t where t.userId = :userId")
    void deleteAllOfUser(@Param("userId") UUID userId);

    @Transactional
    @Modifying
    @Query("delete from RefreshToken t where t.expiresAt < :before")
    int deleteExpiredBefore(@Param("before") OffsetDateTime before);
}
