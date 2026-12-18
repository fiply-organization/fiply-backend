package com.fiply.ranks.internal.web;

import com.fiply.ranks.RankTier;
import com.fiply.ranks.internal.RankDirection;
import com.fiply.ranks.internal.RankFormDay;
import com.fiply.ranks.internal.RankHistoryEntry;
import com.fiply.ranks.internal.RankSeasonView;
import com.fiply.ranks.internal.RankService;
import com.fiply.ranks.internal.RankView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class RankControllerTest {

    private static final OffsetDateTime WHEN = OffsetDateTime.of(2026, 8, 12, 20, 0, 0, 0, ZoneOffset.UTC);
    private static final OffsetDateTime NEXT_START = OffsetDateTime.of(2027, 1, 1, 0, 0, 0, 0,
            ZoneOffset.ofHours(1));
    private static final RankSeasonView AUTUMN = new RankSeasonView("2026-AUTUMN", "AUTUMN", 2026, 2,
            LocalDate.of(2026, 8, 1), LocalDate.of(2026, 12, 31),
            OffsetDateTime.of(2027, 1, 1, 0, 0, 0, 0, ZoneOffset.ofHours(1)), true);

    @Mock
    RankService rankService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new RankController(rankService))
                .setMessageConverters(new JacksonJsonHttpMessageConverter())
                .build();
    }

    @Test
    void rank_showsTheTierTheBarAndTheSeason() throws Exception {
        when(rankService.myRank("football")).thenReturn(new RankView("football", RankTier.GOLD_3, 64,
                new RankView.Progress(64, 100), 15, 72, 50, 50, 37, 0.31, 41, WHEN, RankTier.GOLD_4, 7, null, null, null,
                null, 4, AUTUMN,
                LocalDate.of(2027, 1, 1), NEXT_START));

        mockMvc.perform(get("/api/me/rank"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tier").value("GOLD_3"))
                .andExpect(jsonPath("$.rating").value(64))
                .andExpect(jsonPath("$.progress.current").value(64))
                .andExpect(jsonPath("$.progress.target").value(100))
                .andExpect(jsonPath("$.firstRankThreshold").value(15))
                .andExpect(jsonPath("$.windowPredictions").value(50))
                .andExpect(jsonPath("$.windowSize").value(50))
                .andExpect(jsonPath("$.windowPoints").value(37))
                .andExpect(jsonPath("$.wonPredictions").value(41))
                .andExpect(jsonPath("$.longestPointsStreak").value(4))
                .andExpect(jsonPath("$.position").value(7))
                .andExpect(jsonPath("$.eliteScore").doesNotExist())
                .andExpect(jsonPath("$.season.key").value("2026-AUTUMN"))
                .andExpect(jsonPath("$.season.year").value(2026))
                .andExpect(jsonPath("$.season.act").value(2))
                .andExpect(jsonPath("$.season.endsAt").value("2027-01-01T00:00:00+01:00"))
                .andExpect(jsonPath("$.nextSeasonStartsOn").value("2027-01-01"))
                .andExpect(jsonPath("$.nextSeasonStartsAt").value("2027-01-01T00:00:00+01:00"));
    }

    @Test
    void rank_beforeTheFifteenthSettledBetTheBarCountsBets() throws Exception {
        when(rankService.myRank("football")).thenReturn(new RankView("football", RankTier.UNRANKED, 0,
                new RankView.Progress(9, 15), 15, 9, 9, 50, 6, 0.25, 3, null, null, null, null, null, null, null, 0, AUTUMN,
                LocalDate.of(2027, 1, 1), NEXT_START));

        mockMvc.perform(get("/api/me/rank").param("sport", "football"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tier").value("UNRANKED"))
                .andExpect(jsonPath("$.progress.current").value(9))
                .andExpect(jsonPath("$.progress.target").value(15))
                .andExpect(jsonPath("$.changedAt").doesNotExist());
    }

    @Test
    void history_readsAsTheClimbNewestFirst() throws Exception {
        when(rankService.myHistory("football")).thenReturn(List.of(
                new RankHistoryEntry("2026-AUTUMN", RankTier.SILVER_5, RankTier.GOLD_1, RankDirection.UP, 0, WHEN),
                new RankHistoryEntry("2026-AUTUMN", null, RankTier.SILVER_4, RankDirection.FIRST, 50,
                        WHEN.minusMonths(1))));

        mockMvc.perform(get("/api/me/rank/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tier").value("GOLD_1"))
                .andExpect(jsonPath("$[0].direction").value("UP"))
                .andExpect(jsonPath("$[0].seasonKey").value("2026-AUTUMN"))
                .andExpect(jsonPath("$[1].previousTier").doesNotExist())
                .andExpect(jsonPath("$[1].direction").value("FIRST"));
    }

    @Test
    void form_takesTheNumberOfDaysAndMarksTheSeasonOfEachDay() throws Exception {
        when(rankService.myForm("football", 30)).thenReturn(List.of(
                new RankFormDay(LocalDate.of(2026, 7, 31), null, null, null),
                new RankFormDay(LocalDate.of(2026, 8, 1), "2026-AUTUMN", RankTier.UNRANKED,
                        new RankView.Progress(0, 15))));

        mockMvc.perform(get("/api/me/rank/form").param("days", "30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].seasonKey").doesNotExist())
                .andExpect(jsonPath("$[1].seasonKey").value("2026-AUTUMN"))
                .andExpect(jsonPath("$[1].tier").value("UNRANKED"));
    }

    @Test
    void form_showsSevenDaysByDefault() throws Exception {
        when(rankService.myForm("football", 7)).thenReturn(List.of());

        mockMvc.perform(get("/api/me/rank/form"))
                .andExpect(status().isOk());
    }

    @Test
    void form_refusesMoreThanNinetyDays() throws Exception {
        mockMvc.perform(get("/api/me/rank/form").param("days", "91"))
                .andExpect(status().isBadRequest());
    }
}
