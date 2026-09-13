package com.typer.ranks.internal.web;

import com.typer.ranks.RankTier;
import com.typer.ranks.internal.RankDirection;
import com.typer.ranks.internal.RankHistoryEntry;
import com.typer.ranks.internal.RankService;
import com.typer.ranks.internal.RankView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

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
    void rank_showsTheTierAndHowFarIntoItThePlayerIs() throws Exception {
        when(rankService.myRank()).thenReturn(new RankView(RankTier.GOLD_3, 64,
                new RankView.Progress(4, 6), 50, 0.62, WHEN));

        mockMvc.perform(get("/api/me/rank"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tier").value("GOLD_3"))
                .andExpect(jsonPath("$.rating").value(64))
                .andExpect(jsonPath("$.progress.current").value(4))
                .andExpect(jsonPath("$.progress.target").value(6));
    }

    @Test
    void rank_beforeTheTenthSettledBetTheBarCountsBets() throws Exception {
        when(rankService.myRank()).thenReturn(new RankView(RankTier.UNRANKED, 12,
                new RankView.Progress(4, 10), 4, 0.25, null));

        mockMvc.perform(get("/api/me/rank"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tier").value("UNRANKED"))
                .andExpect(jsonPath("$.progress.target").value(10))
                .andExpect(jsonPath("$.changedAt").doesNotExist());
    }

    @Test
    void history_readsAsTheClimbNewestFirst() throws Exception {
        when(rankService.myHistory()).thenReturn(List.of(
                new RankHistoryEntry(RankTier.SILVER_5, RankTier.GOLD_1, RankDirection.UP, 48, WHEN),
                new RankHistoryEntry(null, RankTier.BRONZE_1, RankDirection.FIRST, 6, WHEN.minusMonths(1))));

        mockMvc.perform(get("/api/me/rank/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tier").value("GOLD_1"))
                .andExpect(jsonPath("$[0].direction").value("UP"))
                .andExpect(jsonPath("$[1].previousTier").doesNotExist())
                .andExpect(jsonPath("$[1].direction").value("FIRST"));
    }
}
