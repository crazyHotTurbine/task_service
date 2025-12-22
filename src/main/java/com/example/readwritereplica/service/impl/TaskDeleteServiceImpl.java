package com.example.readwritereplica.service.impl;

import com.example.readwritereplica.repository.TaskRepository;
import com.example.readwritereplica.service.TaskDeleteService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TaskDeleteServiceImpl implements TaskDeleteService {

    private final TaskRepository taskRepository;

    @Override
    public long delete(long taskId) {
        return taskRepository.delete(taskId);
    }

    @Override
    public int cleanUp(int batchSize) {
        return taskRepository.clean(batchSize);
    }
}
