package com.example.readwritereplica.service;

import com.example.readwritereplica.model.response.TaskMoveResponse;

public interface TaskMoveService {
    TaskMoveResponse move(Long taskId, Long afterTaskId);

    TaskMoveResponse attemptMove(Long taskId, Long afterTaskId);
}
