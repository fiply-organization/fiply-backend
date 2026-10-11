package com.fiply.users.internal.domain;

import com.fiply.users.internal.identity.EmailCodePurpose;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmailLoginCodeRepository extends JpaRepository<EmailLoginCode, UUID> {

    Optional<EmailLoginCode> findFirstByEmailAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(
            String email, EmailCodePurpose purpose);

    List<EmailLoginCode> findByEmailAndPurposeAndConsumedAtIsNull(String email, EmailCodePurpose purpose);

    @Modifying
    @Query("update EmailLoginCode c set c.attempts = c.attempts + 1 where c.id = :id")
    void countFailedAttempt(@Param("id") UUID id);

    @Modifying
    @Query("delete from EmailLoginCode c where c.userId = :userId or (c.userId is null and c.email = :email)")
    void deleteAllOfUser(@Param("userId") UUID userId, @Param("email") String email);
}
