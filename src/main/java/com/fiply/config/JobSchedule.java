package com.fiply.config;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
@RequiredArgsConstructor
class JobSchedule {

    private final List<ScheduledTaskHolder> holders;

    Map<String, Instant> nextStarts() {
        Map<String, Instant> starts = new HashMap<>();
        for (ScheduledTaskHolder holder : holders) {
            for (ScheduledTask task : holder.getScheduledTasks()) {
                Instant next = task.nextExecution();
                if (next != null) {
                    lockName(task.toString()).ifPresent(name -> starts.put(name, next));
                }
            }
        }
        return starts;
    }

    private static Optional<String> lockName(String qualifiedMethod) {
        int dot = qualifiedMethod.lastIndexOf('.');
        if (dot < 0) {
            return Optional.empty();
        }
        Class<?> type;
        try {
            type = ClassUtils.getUserClass(ClassUtils.forName(qualifiedMethod.substring(0, dot), null));
        } catch (ClassNotFoundException e) {
            return Optional.empty();
        }
        String method = qualifiedMethod.substring(dot + 1);
        return Arrays.stream(type.getDeclaredMethods())
                .filter(candidate -> candidate.getName().equals(method))
                .map(candidate -> candidate.getAnnotation(SchedulerLock.class))
                .filter(lock -> lock != null)
                .map(SchedulerLock::name)
                .findFirst();
    }
}
