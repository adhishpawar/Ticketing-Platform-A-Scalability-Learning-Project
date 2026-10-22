package com.ticketing.shared;

import java.util.Map;

import org.springframework.http.HttpStatus;

/**
 * A business-rule failure that maps to an HTTP problem response. {@code code} is a stable,
 * machine-readable identifier; {@code properties} adds context (e.g. tickets still available).
 */
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final Map<String, Object> properties;

    protected ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, Map.of());
    }

    protected ApiException(HttpStatus status, String code, String message, Map<String, Object> properties) {
        super(message);
        this.status = status;
        this.code = code;
        this.properties = Map.copyOf(properties);
    }

    public HttpStatus status() { return status; }
    public String code() { return code; }
    public Map<String, Object> properties() { return properties; }
}
