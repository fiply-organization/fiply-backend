package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.exception.ApiFootballRateLimitException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SyncStepsTest {

    @Test
    void aStepThatWorksLetsTheLoopGoOn() {
        assertThat(SyncSteps.apply("Test sync", "fixture apiId=1", () -> { })).isTrue();
        assertThat(SyncSteps.attempt("Test sync", "fixture apiId=1", () -> { })).isTrue();
    }

    @Test
    void aFailedOrRacedItemIsSkippedWithoutStoppingTheLoop() {
        assertThat(SyncSteps.apply("Test sync", "fixture apiId=1", () -> {
            throw new ObjectOptimisticLockingFailureException("Fixture", 1L);
        })).isFalse();
        assertThat(SyncSteps.attempt("Test sync", "fixture apiId=1", () -> {
            throw new DataIntegrityViolationException("null team");
        })).as("only the provider asking us to back off stops the loop").isTrue();
    }

    @Test
    void aBackoffStopsTheOuterLoopAndPassesThroughAnInnerStep() {
        assertThat(SyncSteps.attempt("Test sync", "fixtures [1]", () -> {
            throw new ApiFootballRateLimitException("daily limit");
        })).isFalse();
        assertThatThrownBy(() -> SyncSteps.apply("Test sync", "fixture apiId=1", () -> {
            throw new ApiFootballRateLimitException("daily limit");
        })).isInstanceOf(ApiFootballRateLimitException.class);
    }
}
