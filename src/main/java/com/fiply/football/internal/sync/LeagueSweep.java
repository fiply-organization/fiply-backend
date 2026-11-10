package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;

import java.util.function.LongConsumer;

@Slf4j
final class LeagueSweep {

    private LeagueSweep() {
    }

    static void run(FootballSyncProperties properties, String job, LongConsumer syncLeague) {
        if (!properties.isEnabled()) {
            return;
        }
        for (Long leagueApiId : properties.leagueApiIds()) {
            try {
                syncLeague.accept(leagueApiId);
            } catch (ApiFootballBackoffException e) {
                log.warn("{} aborted at league apiId={}: {}", job, leagueApiId, e.getMessage());
                return;
            } catch (OptimisticLockingFailureException e) {
                log.warn("{} hit a concurrent update for league apiId={}, retrying on the next run", job, leagueApiId);
            } catch (RuntimeException e) {
                log.error("{} failed for league apiId={}", job, leagueApiId, e);
            }
        }
    }
}
