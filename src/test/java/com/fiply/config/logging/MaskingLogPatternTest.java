package com.fiply.config.logging;

import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.PatternLayout;
import ch.qos.logback.classic.spi.LoggingEvent;
import ch.qos.logback.core.status.Status;
import org.junit.jupiter.api.Test;
import org.slf4j.event.Level;

import static org.assertj.core.api.Assertions.assertThat;

class MaskingLogPatternTest {

    private static final String JWT = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJhYmNkZWZnaCJ9.c2lnbmF0dXJlLXZhbHVl";

    private PatternLayout layout(LoggerContext context, String pattern) {
        PatternLayout layout = new PatternLayout();
        layout.setContext(context);
        layout.getInstanceConverterMap().put("m", MaskingMessageConverter::new);
        layout.getInstanceConverterMap().put("maskedEx", MaskingThrowableConverter::new);
        layout.setPattern(pattern);
        layout.start();
        return layout;
    }

    private LoggingEvent event(LoggerContext context, String message, Throwable throwable) {
        return event(context, message, throwable, java.util.Map.of());
    }

    private LoggingEvent event(LoggerContext context, String message, Throwable throwable,
                               java.util.Map<String, String> mdc) {
        LoggingEvent event = new LoggingEvent();
        event.setMDCPropertyMap(mdc);
        event.setLoggerName("com.fiply.test");
        event.setLevel(ch.qos.logback.classic.Level.convertAnSLF4JLevel(Level.ERROR));
        event.setMessage(message);
        event.setLoggerContextRemoteView(context.getLoggerContextRemoteView());
        if (throwable != null) {
            event.setThrowableProxy(new ch.qos.logback.classic.spi.ThrowableProxy(throwable));
        }
        return event;
    }

    @Test
    void theMessageConverterMasksAnEmailWithoutLosingItsDomain() {
        LoggerContext context = new LoggerContext();
        PatternLayout layout = layout(context, "%m");

        String rendered = layout.doLayout(event(context,
                "Key (email)=(jan.kowalski@example.com) already exists", null));

        assertThat(rendered).isEqualTo("Key (email)=(<email>@example.com) already exists");
    }

    @Test
    void theMessageConverterMasksATokenNobodyRememberedToMask() {
        LoggerContext context = new LoggerContext();
        PatternLayout layout = layout(context, "%m");

        String rendered = layout.doLayout(event(context, "refresh failed for token=" + JWT, null));

        assertThat(rendered)
                .as("this is the whole point: masking must not depend on the call site remembering")
                .isEqualTo("refresh failed for token=<jwt>");
    }

    @Test
    void theThrowableConverterMasksInsideTheStackTrace() {
        LoggerContext context = new LoggerContext();
        PatternLayout layout = layout(context, "%maskedEx");

        String rendered = layout.doLayout(event(context, "boom",
                new IllegalStateException("duplicate key value: (email)=(jan.kowalski@example.com)")));

        assertThat(rendered).contains("<email>@example.com").doesNotContain("jan.kowalski@");
    }

    private LoggerContext configuredFromShippedFile() throws Exception {
        LoggerContext context = new LoggerContext();
        ch.qos.logback.classic.joran.JoranConfigurator configurator = new ch.qos.logback.classic.joran.JoranConfigurator();
        configurator.setContext(context);
        configurator.doConfigure(getClass().getResourceAsStream("/logback-spring.xml"));
        return context;
    }

    @Test
    void theShippedLogbackConfigurationParsesWithoutErrors() throws Exception {
        LoggerContext context = configuredFromShippedFile();

        assertThat(context.getStatusManager().getCopyOfStatusList())
                .as("a broken logging configuration fails silently in production")
                .noneMatch(status -> status.getLevel() == Status.ERROR);
    }

    @Test
    void theShippedConsoleAppenderMasksWithoutAnybodyAskingIt() throws Exception {
        LoggerContext context = configuredFromShippedFile();
        ch.qos.logback.core.ConsoleAppender<ch.qos.logback.classic.spi.ILoggingEvent> console =
                (ch.qos.logback.core.ConsoleAppender<ch.qos.logback.classic.spi.ILoggingEvent>)
                        context.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME).getAppender("CONSOLE");
        ch.qos.logback.core.encoder.Encoder<ch.qos.logback.classic.spi.ILoggingEvent> encoder = console.getEncoder();

        String rendered = new String(encoder.encode(event(context,
                "login code for jan.kowalski@example.com with token=" + JWT, null)));

        assertThat(rendered)
                .as("overriding %m is the whole mechanism: if it stops winning over the built-in "
                        + "converter, every log line silently goes back to leaking")
                .contains("<email>@example.com")
                .contains("<jwt>")
                .doesNotContain("jan.kowalski@")
                .doesNotContain(JWT);
    }

    @Test
    void theShippedConsoleAppenderPrefixesARequestLineWithItsIdAndUser() throws Exception {
        LoggerContext context = configuredFromShippedFile();
        ch.qos.logback.core.ConsoleAppender<ch.qos.logback.classic.spi.ILoggingEvent> console =
                (ch.qos.logback.core.ConsoleAppender<ch.qos.logback.classic.spi.ILoggingEvent>)
                        context.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME).getAppender("CONSOLE");
        LoggingEvent withRequest = event(context, "inside a request", null, java.util.Map.of(
                RequestContextConverter.REQUEST_ID, "req-1234",
                RequestContextConverter.USER_ID, "user-5678"));
        LoggingEvent scheduled = event(context, "nightly job", null);

        String request = new String(console.getEncoder().encode(withRequest));
        String job = new String(console.getEncoder().encode(scheduled));

        assertThat(request).contains("[req=req-1234 user=user-5678] ");
        assertThat(job).doesNotContain("[req=");
    }
}
