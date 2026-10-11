package com.fiply;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {"football.sync.enabled=false", "spring.cache.type=none",
        "app.auth.code-sends.spacing=0s"})
@Import(TestcontainersConfiguration.class)
public @interface IntegrationTest {
}
