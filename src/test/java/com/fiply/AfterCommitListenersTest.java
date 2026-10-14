package com.fiply;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.ClassUtils;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AfterCommitListenersTest {

    @Test
    void everyAfterCommitListenerRunsOffTheCommittingThreadAndPushesHaveTheirOwnPool() {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Component.class));
        List<String> pushListeners = new ArrayList<>();
        List<String> blocking = new ArrayList<>();
        List<String> onSharedPool = new ArrayList<>();
        for (BeanDefinition candidate : scanner.findCandidateComponents("com.fiply")) {
            Class<?> type = ClassUtils.resolveClassName(candidate.getBeanClassName(), getClass().getClassLoader());
            for (Method method : type.getDeclaredMethods()) {
                TransactionalEventListener listener =
                        AnnotatedElementUtils.findMergedAnnotation(method, TransactionalEventListener.class);
                if (listener == null || listener.phase() != TransactionPhase.AFTER_COMMIT) {
                    continue;
                }
                String name = type.getSimpleName() + "." + method.getName();
                Async async = AnnotatedElementUtils.findMergedAnnotation(method, Async.class);
                if (async == null) {
                    blocking.add(name);
                }
                if (AnnotatedElementUtils.hasAnnotation(method, ApplicationModuleListener.class)) {
                    continue;
                }
                pushListeners.add(name);
                if (async != null && !"pushExecutor".equals(async.value())) {
                    onSharedPool.add(name);
                }
            }
        }

        assertThat(pushListeners).as("the scan must actually find the push listeners").isNotEmpty();
        assertThat(blocking)
                .as("an after-commit listener still holds the request's database connection until it returns, "
                        + "so a slow push provider would drain the pool")
                .isEmpty();
        assertThat(onSharedPool)
                .as("on the shared pool a push waits behind every task a settlement fans out")
                .isEmpty();
    }
}
