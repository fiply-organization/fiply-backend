package com.fiply.config;

import com.fiply.shared.JobRuns;
import lombok.SneakyThrows;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.aop.Advisor;
import org.springframework.aop.support.AopUtils;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.task.SimpleAsyncTaskSchedulerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.core.Ordered;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler;

import javax.sql.DataSource;
import java.util.concurrent.atomic.AtomicReference;

@Configuration
@EnableSchedulerLock(defaultLockAtMostFor = "PT10M", order = SchedulingConfig.LOCK_ORDER)
class SchedulingConfig {

    static final int LOCK_ORDER = Ordered.LOWEST_PRECEDENCE - 2;
    private static final int RUN_ORDER = Ordered.LOWEST_PRECEDENCE - 1;

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static Advisor jobRunAdvisor(ObjectProvider<JobRuns> jobRuns) {
        MethodInterceptor recorded = invocation -> {
            SchedulerLock lock = AopUtils.getMostSpecificMethod(invocation.getMethod(),
                    invocation.getThis().getClass()).getAnnotation(SchedulerLock.class);
            AtomicReference<Object> result = new AtomicReference<>();
            jobRuns.getObject().record(lock.name(), () -> result.set(proceed(invocation)));
            return result.get();
        };
        DefaultPointcutAdvisor advisor = new DefaultPointcutAdvisor(
                AnnotationMatchingPointcut.forMethodAnnotation(SchedulerLock.class), recorded);
        advisor.setOrder(RUN_ORDER);
        return advisor;
    }

    @SneakyThrows
    private static Object proceed(MethodInvocation invocation) {
        return invocation.proceed();
    }

    @Bean(name = "taskScheduler")
    SimpleAsyncTaskScheduler taskScheduler(SimpleAsyncTaskSchedulerBuilder builder) {
        return builder.build();
    }

    @Bean
    LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .usingDbTime()
                .build());
    }
}
