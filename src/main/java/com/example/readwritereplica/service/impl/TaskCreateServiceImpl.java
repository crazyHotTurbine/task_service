package com.example.readwritereplica.service.impl;

import com.example.readwritereplica.repository.TaskRepository;
import com.example.readwritereplica.service.TaskCreateService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class TaskCreateServiceImpl implements TaskCreateService {

    private final TaskRepository taskRepository;

    @Override
    public Long create(final String name) {
        return taskRepository.create(name);
    }
}