package com.example.readwritereplica.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record TaskUpdateRequest(
        @NotNull(message = "ID задачи обязателен")
        Long id,

        @NotBlank(message = "Название задачи должно содержать минимум один символ")
        String name
) {
}
