package com.example.readwritereplica.service.scheduler;

import com.example.readwritereplica.service.RateLimitService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RateLimitCleanupScheduler {

    private final RateLimitService rateLimitService;

    @Scheduled(cron = "0 0 2 * * ?", zone = "UTC")
    public void cleanupExpiredRateLimits() {
        log.info("Clean up start");
        try {
            int deleted = rateLimitService.cleanupExpiredRecords();
            if (deleted > 0) {
                log.debug("Cleaned up {} expired rate limit records", deleted);
            }
        } catch (Exception e) {
            log.error("Error cleaning up expired rate limits", e);
        }
    }
}