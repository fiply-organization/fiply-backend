package com.typer.config.logging;

import ch.qos.logback.classic.spi.IThrowableProxy;
import com.typer.shared.LogMasking;
import org.springframework.boot.logging.logback.ExtendedWhitespaceThrowableProxyConverter;

public class MaskingThrowableConverter extends ExtendedWhitespaceThrowableProxyConverter {

    @Override
    protected String throwableProxyToString(IThrowableProxy proxy) {
        return LogMasking.apply(super.throwableProxyToString(proxy));
    }
}
