package com.typer.groups.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GroupMemberRepository extends JpaRepository<GroupMember, Long> {

    List<GroupMember> findByGroup(Group group);

    Optional<GroupMember> findByGroupAndUserId(Group group, UUID userId);

    List<GroupMember> findByUserId(UUID userId);

    boolean existsByUserId(UUID userId);

    void deleteByGroup(Group group);
}
