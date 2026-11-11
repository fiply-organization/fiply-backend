package com.fiply.groups.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GroupMemberRepository extends JpaRepository<GroupMember, Long> {

    List<GroupMember> findByGroup(Group group);

    List<GroupMember> findByGroupOrderByJoinedAtAscIdAsc(Group group);

    long countByGroup(Group group);

    long countByUserId(UUID userId);

    @Query("""
            select g from GroupMember m join m.group g
            where m.userId = :userId
              and m.role = com.fiply.groups.internal.domain.MemberRole.OWNER
              and exists (select 1 from GroupMember other where other.group = g and other.userId <> :userId)
            order by g.name, g.id
            """)
    List<Group> findLedWithOthers(UUID userId);

    Optional<GroupMember> findByGroupAndUserId(Group group, UUID userId);

    Optional<GroupMember> findByGroupAndShareToken(Group group, String shareToken);

    List<GroupMember> findByUserId(UUID userId);

    boolean existsByUserId(UUID userId);

    void deleteByGroup(Group group);
}
