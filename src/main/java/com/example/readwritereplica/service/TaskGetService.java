package com.example.readwritereplica.service;

import com.example.readwritereplica.model.response.TaskResponse;

import java.util.List;

public interface TaskGetService {
    List<TaskResponse> get(long lastId, int size);

    TaskResponse get(long id);

    List<TaskResponse> get(List<Long> ids);
}
