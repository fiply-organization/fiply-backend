package com.fiply.groups.internal.web;

import com.fiply.groups.GroupInfo;
import com.fiply.groups.GroupsApi;
import com.fiply.groups.internal.GroupLimitsView;
import com.fiply.groups.internal.GroupQueryService;
import com.fiply.groups.internal.port.CurrentUserPort;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Groups", description = "The authenticated user's prediction groups.")
@RestController
@RequestMapping("/api/me/groups")
@RequiredArgsConstructor
class MeGroupsController {

    private final CurrentUserPort currentUserPort;
    private final GroupsApi groupsApi;
    private final GroupQueryService queryService;

    @Operation(summary = "My groups",
            description = "Groups the authenticated user belongs to, each flagged with whether they own it and "
                    + "carrying everything a group card shows: how many players are in it, the first few of "
                    + "them for the avatars, and where the caller stands inside it.")
    @GetMapping
    List<GroupInfo> myGroups() {
        return groupsApi.userGroups(currentUserPort.currentUserId());
    }

    @Operation(summary = "My group limits",
            description = "How many players and competitions a group may have, how many groups the caller may "
                    + "create and how many they already did, and the wrong invite code lock. The app reads the "
                    + "values from here instead of hard-coding them; they may differ per player later.")
    @GetMapping("/limits")
    GroupLimitsView limits() {
        return queryService.limits();
    }
}
