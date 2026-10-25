package com.fiply.config.logging;

import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

import java.util.Map;

public class RequestContextConverter extends ClassicConverter {

    public static final String REQUEST_ID = "requestId";
    public static final String USER_ID = "userId";

    @Override
    public String convert(ILoggingEvent event) {
        Map<String, String> mdc = event.getMDCPropertyMap();
        String requestId = mdc.get(REQUEST_ID);
        if (requestId == null) {
            return "";
        }
        String userId = mdc.get(USER_ID);
        return userId == null
                ? "[req=" + requestId + "] "
                : "[req=" + requestId + " user=" + userId + "] ";
    }
}
