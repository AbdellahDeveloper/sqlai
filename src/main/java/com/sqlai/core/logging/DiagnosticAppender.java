package com.sqlai.core.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;

public final class DiagnosticAppender extends AppenderBase<ILoggingEvent> {
    @Override
    protected void append(ILoggingEvent event) {
        if (event.getLevel().isGreaterOrEqual(Level.WARN)) {
            String source = event.getLoggerName();
            var exception = event.getThrowableProxy();
            String detail = source + (exception == null ? "" : " - " + exception.getClassName());
            if (event.getLevel().isGreaterOrEqual(Level.ERROR)) {
                LogCategory.APPLICATION.log(Logger.Level.ERROR, "Component error", detail);
            } else {
                LogCategory.APPLICATION.warning("Component warning", detail);
            }
        }
    }
}
