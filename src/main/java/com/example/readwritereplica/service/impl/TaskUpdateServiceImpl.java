package com.example.readwritereplica.service.impl;

import com.example.readwritereplica.model.request.TaskUpdateRequest;
import com.example.readwritereplica.repository.TaskRepository;
import com.example.readwritereplica.service.TaskUpdateService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class TaskUpdateServiceImpl implements TaskUpdateService {

    private final TaskRepository taskRepository;

    @Override
    public long upload(final TaskUpdateRequest request) {
        return taskRepository.update(request.name(), request.id());
    }
}
