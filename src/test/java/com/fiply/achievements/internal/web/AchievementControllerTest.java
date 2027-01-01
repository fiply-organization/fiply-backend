package com.fiply.achievements.internal.web;

import com.fiply.achievements.internal.AchievementSeen;
import com.fiply.achievements.internal.AchievementService;
import com.fiply.achievements.internal.BadgeService;
import com.fiply.achievements.internal.PlayerNotVisibleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AchievementControllerTest {

    private static final UUID GONE = UUID.randomUUID();

    private final AchievementService achievementService = mock(AchievementService.class);
    private final BadgeService badgeService = mock(BadgeService.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AchievementController(achievementService),
                        new PlayerAchievementController(achievementService), new PlayerBadgeController(badgeService))
                .setControllerAdvice(new AchievementExceptionHandler())
                .build();
    }

    private void postSeen(String body, int expected) throws Exception {
        mockMvc.perform(post("/api/me/achievements/seen").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(expected));
    }

    @Test
    void seenPassesTheLevelsOn() throws Exception {
        postSeen("{\"items\":[{\"key\":\"SCORERS\",\"level\":2}]}", 204);

        verify(achievementService).markSeen(List.of(new AchievementSeen("SCORERS", 2)));
    }

    @Test
    void seenRefusesAnEmptyListAnItemWithoutAKeyAndALevelBelowOne() throws Exception {
        postSeen("{}", 400);
        postSeen("{\"items\":[]}", 400);
        postSeen("{\"items\":[null]}", 400);
        postSeen("{\"items\":[{\"level\":2}]}", 400);
        postSeen("{\"items\":[{\"key\":\"SCORERS\",\"level\":0}]}", 400);

        verify(achievementService, never()).markSeen(any());
    }

    @Test
    void aPlayerWhoDoesNotExistIsNotFound() throws Exception {
        when(achievementService.of(GONE)).thenThrow(new PlayerNotVisibleException(GONE));
        when(badgeService.of(GONE)).thenThrow(new PlayerNotVisibleException(GONE));

        mockMvc.perform(get("/api/users/" + GONE + "/achievements")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/users/" + GONE + "/badges")).andExpect(status().isNotFound());
    }
}
