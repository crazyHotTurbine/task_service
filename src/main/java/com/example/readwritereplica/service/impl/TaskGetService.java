package com.example.readwritereplica.service.impl;

import com.example.readwritereplica.model.response.TaskResponse;
import com.example.readwritereplica.repository.TaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TaskGetService implements com.example.readwritereplica.service.TaskGetService {

    private final TaskRepository taskRepository;

    @Override
    public List<TaskResponse> get(long lastId, int size) {
        return taskRepository.findWithPagination(lastId, size);
    }

    @Override
    public TaskResponse get(long id) {
        return taskRepository.findById(id);
    }

    @Override
    public List<TaskResponse> get(List<Long> ids) {
        return taskRepository.findByIds(ids);
    }
}
