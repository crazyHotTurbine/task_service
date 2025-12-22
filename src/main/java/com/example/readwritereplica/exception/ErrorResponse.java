package com.example.readwritereplica.exception;

import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Map;

@Getter
public class ErrorResponse {
    private final String errorCode;
    private final String message;
    private final int status;
    private final LocalDateTime timestamp;
    private Map<String, String> details;

    public ErrorResponse(String errorCode, String message, int status, LocalDateTime timestamp) {
        this.errorCode = errorCode;
        this.message = message;
        this.status = status;
        this.timestamp = timestamp;
    }

    public ErrorResponse(String errorCode, String message, int status, LocalDateTime timestamp,
                         Map<String, String> details) {
        this.errorCode = errorCode;
        this.message = message;
        this.status = status;
        this.timestamp = timestamp;
        this.details = details;
    }
}