package com.example.readwritereplica.model.request;

import jakarta.validation.constraints.NotNull;

public record TaskMoveRequest(@NotNull Long afterTaskId) {
}