package com.fiply.football.internal.sync;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class SyncJobTest {

    private static final Set<String> NOT_STARTED_BY_HAND = Set.of("football.live-fixtures");
    private static final Duration DEFAULT_LOCK_AT_MOST_FOR = Duration.ofMinutes(10);

    private static Map<String, Duration> scheduledFootballLocks() {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Component.class));
        Map<String, Duration> locks = new HashMap<>();
        for (BeanDefinition candidate : scanner.findCandidateComponents("com.fiply.football")) {
            Class<?> type = ClassUtils.resolveClassName(candidate.getBeanClassName(), SyncJobTest.class.getClassLoader());
            for (Method method : type.getDeclaredMethods()) {
                SchedulerLock lock = method.getAnnotation(SchedulerLock.class);
                if (lock != null && method.isAnnotationPresent(Scheduled.class)) {
                    locks.put(lock.name(), lock.lockAtMostFor().isEmpty()
                            ? DEFAULT_LOCK_AT_MOST_FOR : Duration.parse(lock.lockAtMostFor()));
                }
            }
        }
        return locks;
    }

    @Test
    void everyScheduledFootballJobButTheLivePollCanBeStartedByHandUnderItsOwnLock() {
        Map<String, Duration> scheduled = scheduledFootballLocks();
        scheduled.keySet().removeAll(NOT_STARTED_BY_HAND);

        assertThat(Arrays.stream(SyncJob.values()).collect(Collectors.toMap(SyncJob::lockName, SyncJob::lockAtMostFor)))
                .as("a hand-started run has to hold the very lock its schedule takes, for as long")
                .isEqualTo(scheduled);
    }

    @Test
    void jobKeysAreUniqueAndFoundByKey() {
        assertThat(Arrays.stream(SyncJob.values()).map(SyncJob::key).distinct().count())
                .isEqualTo(SyncJob.values().length);
        assertThat(SyncJob.byKey("kit-backfill")).contains(SyncJob.KIT_BACKFILL);
        assertThat(SyncJob.byKey("nope")).isEmpty();
    }

    @Test
    void exactlyTheFourQuotaGuardedBackfillsTakeLimits() {
        assertThat(Arrays.stream(SyncJob.values()).filter(SyncJob::backfill))
                .containsExactlyInAnyOrder(SyncJob.RESULT_BACKFILL, SyncJob.MATCH_DETAILS_BACKFILL,
                        SyncJob.KIT_BACKFILL, SyncJob.CLEAN_SHEET_BACKFILL);
    }
}
