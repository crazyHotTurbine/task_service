package com.example.readwritereplica.service.scheduler;

import com.example.readwritereplica.repository.TaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TaskCleanupScheduler {

    private final static int BATCH_SIZE_CLEAN = 100;

    private final TaskRepository taskRepository;

    @Scheduled(cron = "0 0 2 * * ?", zone = "UTC")
    public void cleanUp() {
        log.info("Start process clean tasks table!");
        long countCleanTasks = 0;
        while (true) {
            int countDelete = taskRepository.clean(BATCH_SIZE_CLEAN);
            if (countDelete == 0) {
                break;
            }
            countCleanTasks += countDelete;
        }
        log.info(String.format("End process clean tasks table. Cleaned count tacks: %s", countCleanTasks));
    }
}