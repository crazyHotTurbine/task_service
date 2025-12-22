package com.example.readwritereplica.exception;

public class AdvisoryLockException extends RuntimeException {
    public AdvisoryLockException(String message) {
        super(message);
    }
}