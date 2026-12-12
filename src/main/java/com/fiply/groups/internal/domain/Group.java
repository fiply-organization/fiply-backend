package com.fiply.groups.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "groups")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Group {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(name = "invite_code", nullable = false)
    private String inviteCode;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "member_limit")
    private Integer memberLimit;

    @Column(name = "competition_limit")
    private Integer competitionLimit;

    public static Group create(String name, UUID createdBy, OffsetDateTime createdAt) {
        Group group = new Group();
        group.id = UUID.randomUUID();
        group.name = name;
        group.inviteCode = InviteCode.generate();
        group.createdAt = createdAt;
        group.createdBy = createdBy;
        return group;
    }

    public void rename(String name) {
        this.name = name;
    }

    public void changeLimits(Integer memberLimit, Integer competitionLimit) {
        this.memberLimit = memberLimit;
        this.competitionLimit = competitionLimit;
    }

    public String rotateInviteCode() {
        this.inviteCode = InviteCode.generate();
        return this.inviteCode;
    }
}
