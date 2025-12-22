package com.example.readwritereplica.model.response;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.LinkedHashMap;
import java.util.Map;

@Getter
@RequiredArgsConstructor
public class TaskMoveResponse {

    private final boolean success;
    private final Long taskId;
    private final Long newPosition;
    private final Long newVersion;
    private final Integer retryAfterMs;
    private final String errorCode;

    public static TaskMoveResponse success(Long taskId, Long newPosition, Long newVersion) {
        return new TaskMoveResponse(true, taskId, newPosition, newVersion, null, null);
    }

    public static TaskMoveResponse conflict(Long taskId, Integer retryAfterMs) {
        return new TaskMoveResponse(false, taskId, null, null, retryAfterMs, "CONCURRENT_MODIFICATION");
    }

    public static TaskMoveResponse error(Long taskId, String errorCode) {
        return new TaskMoveResponse(false, taskId, null, null, null, errorCode);
    }

    public static ResponseEntity<Map<String, Object>> converter(TaskMoveResponse result) {
        Map<String, Object> response = new LinkedHashMap<>();
        if (result.isSuccess()) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("task_id", result.getTaskId());
            data.put("position", result.getNewPosition());
            data.put("version", result.getNewVersion());

            response.put("success", true);
            response.put("data", data);

            return ResponseEntity.ok(response);
        } else {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("code", result.getErrorCode());
            error.put("message", getErrorMessage(result.getErrorCode()));

            if (result.getRetryAfterMs() != null) {
                error.put("retry_after_ms", result.getRetryAfterMs());
            }

            response.put("success", false);
            response.put("error", error);

            return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
        }
    }

    private static String getErrorMessage(String errorCode) {
        return switch (errorCode) {
            case "CONCURRENT_MODIFICATION" -> "Задача была изменена другим пользователем";
            case "INTERRUPTED" -> "Операция прервана";
            default -> "Внутренняя ошибка сервера";
        };
    }
}