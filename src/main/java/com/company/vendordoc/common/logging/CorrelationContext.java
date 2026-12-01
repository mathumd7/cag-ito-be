package com.company.vendordoc.common.logging;

import org.slf4j.MDC;

import java.util.Optional;
import java.util.UUID;

/**
 * Utility for accessing and generating request correlation and trace IDs.
 */
public final class CorrelationContext {

    public static final String CORRELATION_ID_HEADER = "X-Correlation-ID";
    public static final String MDC_CORRELATION_ID_KEY = "correlationId";

    private CorrelationContext() {
    }

    public static String getCorrelationId() {
        return Optional.ofNullable(MDC.get(MDC_CORRELATION_ID_KEY))
                .orElseGet(() -> UUID.randomUUID().toString());
    }

    public static void setCorrelationId(String correlationId) {
        if (correlationId != null && !correlationId.isBlank()) {
            MDC.put(MDC_CORRELATION_ID_KEY, correlationId);
        } else {
            MDC.put(MDC_CORRELATION_ID_KEY, UUID.randomUUID().toString());
        }
    }

    public static void clear() {
        MDC.remove(MDC_CORRELATION_ID_KEY);
    }
}
