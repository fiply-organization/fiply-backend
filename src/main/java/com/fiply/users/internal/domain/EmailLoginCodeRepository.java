package com.fiply.users.internal.domain;

import com.fiply.users.internal.identity.EmailCodePurpose;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmailLoginCodeRepository extends JpaRepository<EmailLoginCode, UUID> {

    Optional<EmailLoginCode> findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(
            String email, EmailCodePurpose purpose);

    List<EmailLoginCode> findByEmailAndPurposeAndConsumedAtIsNull(String email, EmailCodePurpose purpose);

    @Transactional
    @Modifying
    @Query("update EmailLoginCode c set c.attempts = c.attempts + 1 where c.id = :id and c.attempts < :max "
            + "and c.consumedAt is null and c.expiresAt > :now")
    int claimAttempt(@Param("id") UUID id, @Param("max") int max, @Param("now") OffsetDateTime now);

    @Transactional
    @Modifying
    @Query("update EmailLoginCode c set c.consumedAt = :now where c.id = :id and c.consumedAt is null")
    int markConsumed(@Param("id") UUID id, @Param("now") OffsetDateTime now);

    @Modifying
    @Query("delete from EmailLoginCode c where c.userId = :userId or (c.userId is null and c.email = :email)")
    void deleteAllOfUser(@Param("userId") UUID userId, @Param("email") String email);

    @Transactional
    @Modifying
    @Query("delete from EmailLoginCode c where c.expiresAt < :before")
    int deleteExpiredBefore(@Param("before") OffsetDateTime before);
}
