package com.typer.users.internal.domain;

import com.typer.users.internal.identity.Provider;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserIdentityRepository extends JpaRepository<UserIdentity, UUID> {

    Optional<UserIdentity> findByProviderAndSubject(Provider provider, String subject);

    List<UserIdentity> findByUserIdAndProvider(UUID userId, Provider provider);

    List<UserIdentity> findByUserId(UUID userId);

    @Modifying
    @Query("delete from UserIdentity i where i.userId = :userId")
    void deleteAllOfUser(@Param("userId") UUID userId);
}
