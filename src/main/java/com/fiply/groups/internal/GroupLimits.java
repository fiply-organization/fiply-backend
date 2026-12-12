package com.fiply.groups.internal;

import com.fiply.groups.internal.domain.Group;

import java.time.Duration;

final class GroupLimits {

    static final int MEMBERS = 10;
    static final int COMPETITIONS = 3;
    static final int CREATED_GROUPS = 1;
    static final int JOINED_GROUPS = 20;
    static final int DAILY_INVITES = 20;
    static final int WRONG_CODES_IN_A_ROW = 10;
    static final Duration WRONG_CODE_LOCK = Duration.ofMinutes(15);

    static int membersOf(Group group) {
        return group.getMemberLimit() == null ? MEMBERS : group.getMemberLimit();
    }

    static int competitionsOf(Group group) {
        return group.getCompetitionLimit() == null ? COMPETITIONS : group.getCompetitionLimit();
    }

    private GroupLimits() {
    }
}
