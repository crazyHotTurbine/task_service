package com.example.readwritereplica.model.request;

import jakarta.validation.constraints.NotEmpty;

public record TaskCreateRequest(@NotEmpty(message = "The name of task is NULL or empty!") String name) {
}
