package com.fiply.users.internal;

import com.fiply.shared.LedGroups;

import java.util.List;

public class AccountDeletionRefusedException extends RuntimeException {

    private final transient List<LedGroups.LedGroup> groups;

    public AccountDeletionRefusedException(List<LedGroups.LedGroup> groups) {
        super("Hand over the groups you run with other players before deleting the account");
        this.groups = List.copyOf(groups);
    }

    public List<LedGroups.LedGroup> groups() {
        return groups;
    }
}
