package com.fiply.football.internal.web;

import com.fiply.football.internal.client.config.ApiFootballQuota;
import com.fiply.football.internal.sync.BackfillLimits;
import com.fiply.football.internal.sync.ReferenceSyncService;
import com.fiply.football.internal.sync.SyncJob;
import com.fiply.football.internal.sync.SyncJobBusyException;
import com.fiply.football.internal.sync.SyncJobLocks;
import com.fiply.football.internal.sync.SyncJobRunner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AdminSyncControllerTest {

    @Mock
    ReferenceSyncService referenceSyncService;

    @Mock
    SyncJobRunner syncJobRunner;

    @Mock
    SyncJobLocks syncJobLocks;

    @Mock
    ApiFootballQuota quota;

    @Mock
    AdminActions adminActions;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new AdminSyncController(referenceSyncService, syncJobRunner, syncJobLocks, quota, adminActions))
                .setControllerAdvice(new FootballExceptionHandler())
                .setMessageConverters(new JacksonJsonHttpMessageConverter())
                .build();
    }

    @Test
    void quota_showsTheProvidersLastAnswer() throws Exception {
        when(quota.latest()).thenReturn(Optional.of(new ApiFootballQuota.Snapshot(4870, 7500, 295, 300,
                Instant.parse("2026-10-15T16:00:00Z"))));

        mockMvc.perform(get("/api/admin/sync/quota"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dayRemaining").value(4870))
                .andExpect(jsonPath("$.dayLimit").value(7500))
                .andExpect(jsonPath("$.minuteRemaining").value(295))
                .andExpect(jsonPath("$.minuteLimit").value(300))
                .andExpect(jsonPath("$.observedAt").value("2026-10-15T16:00:00Z"));
    }

    @Test
    void quota_isAllNullBeforeTheProviderWasAskedAnything() throws Exception {
        when(quota.latest()).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/admin/sync/quota"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dayRemaining").value(nullValue()))
                .andExpect(jsonPath("$.observedAt").value(nullValue()));
    }

    @Test
    void jobs_listsEveryJobWithItsLockStateAndTheDefaultLimitsOfABackfill() throws Exception {
        when(syncJobLocks.byLockName()).thenReturn(Map.of(
                "football.kit-backfill", new SyncJobLocks.LockState(true, OffsetDateTime.parse("2026-10-15T16:11:00Z"))));
        when(syncJobRunner.defaultLimits(any())).thenReturn(Optional.empty());
        when(syncJobRunner.defaultLimits(SyncJob.KIT_BACKFILL)).thenReturn(Optional.of(new BackfillLimits(2000, 5000)));

        mockMvc.perform(get("/api/admin/sync/jobs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(SyncJob.values().length)))
                .andExpect(jsonPath("$[?(@.job == 'kit-backfill')].running").value(true))
                .andExpect(jsonPath("$[?(@.job == 'kit-backfill')].lastStartedAt").value("2026-10-15T16:11:00Z"))
                .andExpect(jsonPath("$[?(@.job == 'kit-backfill')].limits.batch").value(2000))
                .andExpect(jsonPath("$[?(@.job == 'kit-backfill')].limits.reserve").value(5000))
                .andExpect(jsonPath("$[?(@.job == 'standings')].running").value(false))
                .andExpect(jsonPath("$[?(@.job == 'standings')].lastStartedAt").value(contains(nullValue())))
                .andExpect(jsonPath("$[?(@.job == 'standings')].limits").value(contains(nullValue())));
    }

    @Test
    void run_startsABackfillWithTheLimitsGivenForThisRun() throws Exception {
        when(syncJobRunner.start(SyncJob.KIT_BACKFILL, null, 1000)).thenReturn(new BackfillLimits(2000, 1000));

        mockMvc.perform(post("/api/admin/sync/jobs/kit-backfill/runs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reserve\":1000}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.job").value("kit-backfill"))
                .andExpect(jsonPath("$.limits.batch").value(2000))
                .andExpect(jsonPath("$.limits.reserve").value(1000));
    }

    @Test
    void run_startsAnyOtherJobWithoutABody() throws Exception {
        mockMvc.perform(post("/api/admin/sync/jobs/standings/runs"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.job").value("standings"))
                .andExpect(jsonPath("$.limits").value(nullValue()));

        verify(syncJobRunner).start(SyncJob.STANDINGS, null, null);
        verify(adminActions).record("RUN_SYNC_JOB", "SYNC_JOB", "standings", null);
    }

    @Test
    void run_refusesLimitsForAJobThatIsNotABackfill() throws Exception {
        mockMvc.perform(post("/api/admin/sync/jobs/standings/runs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reserve\":1000}"))
                .andExpect(status().isBadRequest());

        verify(syncJobRunner, never()).start(any(), any(), any());
    }

    @Test
    void run_refusesANegativeReserve() throws Exception {
        mockMvc.perform(post("/api/admin/sync/jobs/kit-backfill/runs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reserve\":-1}"))
                .andExpect(status().isBadRequest());

        verify(syncJobRunner, never()).start(any(), any(), any());
    }

    @Test
    void run_answersNotFoundForAnUnknownJob() throws Exception {
        mockMvc.perform(post("/api/admin/sync/jobs/nope/runs"))
                .andExpect(status().isNotFound());
    }

    @Test
    void run_answersConflictWhileTheJobIsRunning() throws Exception {
        when(syncJobRunner.start(eq(SyncJob.KIT_BACKFILL), any(), any()))
                .thenThrow(new SyncJobBusyException(SyncJob.KIT_BACKFILL));

        mockMvc.perform(post("/api/admin/sync/jobs/kit-backfill/runs"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Sync job kit-backfill is already running"));
    }
}
