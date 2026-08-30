package com.typer.groups.internal.adapter;

import com.typer.groups.GroupsApi;
import com.typer.shared.PersonalDataContributor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class GroupsPersonalData implements PersonalDataContributor {

    private final GroupsApi groupsApi;

    @Override
    public PersonalDataSection exportFor(UUID userId) {
        List<Membership> memberships = groupsApi.userGroups(userId).stream()
                .map(group -> new Membership(group.id(), group.name(), group.owner(), group.leagueApiIds()))
                .toList();
        return new PersonalDataSection("groups", memberships);
    }

    private record Membership(UUID groupId, String name, boolean owner, List<Long> competitions) {
    }
}
