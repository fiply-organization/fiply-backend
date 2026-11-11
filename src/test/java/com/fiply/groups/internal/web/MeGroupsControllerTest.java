package com.fiply.groups.internal.web;

import com.fiply.groups.GroupInfo;
import com.fiply.groups.GroupMemberPreview;
import com.fiply.groups.GroupsApi;
import com.fiply.groups.internal.GroupLimitsView;
import com.fiply.groups.internal.GroupQueryService;
import com.fiply.groups.internal.port.CurrentUserPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class MeGroupsControllerTest {

    @Mock
    CurrentUserPort currentUserPort;

    @Mock
    GroupsApi groupsApi;

    @Mock
    GroupQueryService queryService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new MeGroupsController(currentUserPort, groupsApi, queryService))
                .setMessageConverters(new JacksonJsonHttpMessageConverter())
                .build();
    }

    @Test
    void myGroups_returnsCurrentUsersGroups() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID groupId = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
        when(currentUserPort.currentUserId()).thenReturn(userId);
        when(groupsApi.userGroups(userId)).thenReturn(List.of(new GroupInfo(groupId, "Ekipa z pracy", List.of(1001L),
                true, 6, List.of(new GroupMemberPreview(userId, "karol", null)), 1)));

        mockMvc.perform(get("/api/me/groups"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(groupId.toString()))
                .andExpect(jsonPath("$[0].name").value("Ekipa z pracy"))
                .andExpect(jsonPath("$[0].leagueApiIds[0]").value(1001))
                .andExpect(jsonPath("$[0].memberCount").value(6))
                .andExpect(jsonPath("$[0].memberPreview[0].login").value("karol"))
                .andExpect(jsonPath("$[0].memberPreview[0].avatar").doesNotExist())
                .andExpect(jsonPath("$[0].myRank").value(1));
    }

    @Test
    void limits_tellTheAppWhatItMayDo() throws Exception {
        when(queryService.limits()).thenReturn(new GroupLimitsView(10, 3, 1, 1, false, 10, 900, 20));

        mockMvc.perform(get("/api/me/groups/limits"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberLimit").value(10))
                .andExpect(jsonPath("$.competitionLimit").value(3))
                .andExpect(jsonPath("$.createdGroupLimit").value(1))
                .andExpect(jsonPath("$.createdGroups").value(1))
                .andExpect(jsonPath("$.canCreateGroup").value(false))
                .andExpect(jsonPath("$.wrongCodeLimit").value(10))
                .andExpect(jsonPath("$.wrongCodeLockSeconds").value(900));
    }
}
