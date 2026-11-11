package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;

@Slf4j
final class SyncSteps {

    private SyncSteps() {
    }

    static boolean attempt(String job, String subject, Runnable step) {
        try {
            apply(job, subject, step);
            return true;
        } catch (ApiFootballBackoffException e) {
            log.warn("{} aborted at {}: {}", job, subject, e.getMessage());
            return false;
        }
    }

    static boolean apply(String job, String subject, Runnable step) {
        try {
            step.run();
            return true;
        } catch (ApiFootballBackoffException e) {
            throw e;
        } catch (OptimisticLockingFailureException e) {
            log.warn("{} hit a concurrent update for {}, retrying on the next run", job, subject);
        } catch (RuntimeException e) {
            log.error("{} failed for {}", job, subject, e);
        }
        return false;
    }

    static boolean unusable(FixtureDto dto) {
        return dto.fixture() == null || dto.fixture().id() == null
                || dto.fixture().status() == null || dto.fixture().status().shortStatus() == null;
    }
}
