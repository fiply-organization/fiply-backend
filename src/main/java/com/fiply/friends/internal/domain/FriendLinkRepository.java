package com.fiply.friends.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface FriendLinkRepository extends JpaRepository<FriendLink, UUID> {

    Optional<FriendLink> findByCode(String code);
}
