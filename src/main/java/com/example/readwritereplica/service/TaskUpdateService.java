package com.example.readwritereplica.service;

import com.example.readwritereplica.model.request.TaskUpdateRequest;

public interface TaskUpdateService {
    long upload(TaskUpdateRequest request);
}
