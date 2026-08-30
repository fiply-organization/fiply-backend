package com.typer.groups.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ruleset_id")
    private PointRuleset ruleset;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    public static Group create(String name, OffsetDateTime createdAt) {
        Group group = new Group();
        group.id = UUID.randomUUID();
        group.name = name;
        group.inviteCode = InviteCode.generate();
        group.createdAt = createdAt;
        return group;
    }

    public void rename(String name) {
        this.name = name;
    }

    public String rotateInviteCode() {
        this.inviteCode = InviteCode.generate();
        return this.inviteCode;
    }

    public void scoreBy(PointRuleset ruleset) {
        this.ruleset = ruleset;
    }

    public void scoreByDefaultRules() {
        this.ruleset = null;
    }
}
