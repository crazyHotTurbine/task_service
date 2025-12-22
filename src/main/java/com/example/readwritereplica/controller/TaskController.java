package com.example.readwritereplica.controller;

import com.example.readwritereplica.model.request.TaskCreateRequest;
import com.example.readwritereplica.model.request.TaskMoveRequest;
import com.example.readwritereplica.model.request.TaskUpdateRequest;
import com.example.readwritereplica.model.response.TaskMoveResponse;
import com.example.readwritereplica.model.response.TaskResponse;
import com.example.readwritereplica.service.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@Validated
@RestController
@RequestMapping("/api/v1/task")
@RequiredArgsConstructor
public class TaskController {

    private final TaskGetService taskGetService;
    private final TaskMoveService taskMoveService;
    private final TaskCreateService taskCreateService;
    private final TaskDeleteService taskDeleteService;
    private final TaskUpdateService taskUpdateService;

    @GetMapping("/fetch-by-pagination")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<List<TaskResponse>> get(
            @Min(1) @Max(Long.MAX_VALUE) @RequestParam(required = false, defaultValue = "0") final Long lastId,
            @NotNull @Min(1) @Max(100) @RequestParam final Integer size) {
        return ResponseEntity.ok(taskGetService.get(lastId, size));
    }

    @GetMapping("/fetch-by-id/{id}")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<TaskResponse> get(
            @NotNull @Min(1) @Max(Long.MAX_VALUE) @PathVariable("id") Long id) {
        return ResponseEntity.ok(taskGetService.get(id));
    }

    @PostMapping("/fetch-by-ids")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<List<TaskResponse>> get(
            @NotNull @Size(min = 1, max = 100) @RequestBody final List<Long> ids) {
        return ResponseEntity.ok(taskGetService.get(ids));
    }

    @PostMapping("/{id}/move")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<Map<String, Object>> move(
            @NotNull @Positive @PathVariable("id") final Long id,
            @Valid @RequestBody final TaskMoveRequest request) {

        TaskMoveResponse result =
                taskMoveService.move(id, request.afterTaskId());

        return TaskMoveResponse.converter(result);
    }

    @PostMapping("/create")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<Long> create(@Valid @RequestBody final TaskCreateRequest request) {
        return ResponseEntity.ok(taskCreateService.create(request.name()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<Long> delete(@NotNull @Positive @PathVariable("id") final Long id) {
        return ResponseEntity.ok(taskDeleteService.delete(id));
    }

    @PutMapping
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<Long> update(@Valid @RequestBody final TaskUpdateRequest request) {
        return ResponseEntity.ok(taskUpdateService.upload(request));
    }
}