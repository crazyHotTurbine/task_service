package com.example.readwritereplica.service;

import com.example.readwritereplica.config.RateLimitConfig;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class RateLimitService {

    private final JdbcTemplate jdbcTemplate;
    private final RateLimitConfig rateLimitConfig;

    @Transactional
    public boolean checkRateLimit(String clientKey, String requestPath) {
        String groupName = rateLimitConfig.findGroupForPath(requestPath);
        if (groupName == null) {
            return true;
        }

        RateLimitConfig.EndpointGroup group = rateLimitConfig.getGroupConfig(groupName);
        LocalDateTime windowStart = getCurrentWindowStart();

        Optional<RateLimitRecord> record = findRateLimitForUpdate(
                clientKey, groupName, windowStart);

        if (record.isPresent()) {
            RateLimitRecord r = record.get();

            if (r.isBlocked()) {
                return false;
            }

            if (r.getRequestCount() >= group.getLimit()) {
                blockUser(clientKey, groupName, windowStart);
                return false;
            }

            incrementCounter(clientKey, groupName, windowStart);
            return true;

        } else {
            createNewRecord(clientKey, groupName, windowStart);
            return true;
        }
    }

    private Optional<RateLimitRecord> findRateLimitForUpdate(
            String clientKey, String groupName, LocalDateTime windowStart) {

        String sql = """
                SELECT id, client_key, endpoint_group, request_count, 
                       window_start, blocked_until, expires_at
                FROM rate_limits 
                WHERE client_key = ? 
                  AND endpoint_group = ? 
                  AND window_start = ?
                FOR UPDATE
                """;

        try {
            RateLimitRecord record = jdbcTemplate.queryForObject(sql,
                    new RateLimitRowMapper(), clientKey, groupName, windowStart);
            return Optional.ofNullable(record);
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private void createNewRecord(String clientKey, String groupName,
                                 LocalDateTime windowStart) {

        String sql = """
                INSERT INTO rate_limits 
                (client_key, endpoint_group, request_count, window_start, expires_at)
                VALUES (?, ?, 1, ?, ?)
                ON CONFLICT (client_key, endpoint_group, window_start) 
                DO UPDATE SET request_count = rate_limits.request_count + 1
                """;

        LocalDateTime expiresAt = LocalDateTime.now()
                .plusHours(rateLimitConfig.getTtlHours());

        jdbcTemplate.update(sql, clientKey, groupName, windowStart, expiresAt);
    }

    private void incrementCounter(String clientKey, String groupName,
                                  LocalDateTime windowStart) {

        String sql = """
                UPDATE rate_limits 
                SET request_count = request_count + 1,
                    updated_at = CURRENT_TIMESTAMP,
                    expires_at = ?
                WHERE client_key = ? 
                  AND endpoint_group = ? 
                  AND window_start = ?
                """;

        LocalDateTime expiresAt = LocalDateTime.now()
                .plusHours(rateLimitConfig.getTtlHours());

        jdbcTemplate.update(sql, expiresAt, clientKey, groupName, windowStart);
    }

    private void blockUser(String clientKey, String groupName,
                           LocalDateTime windowStart) {

        String sql = """
                UPDATE rate_limits 
                SET blocked_until = ?,
                    updated_at = CURRENT_TIMESTAMP
                WHERE client_key = ? 
                  AND endpoint_group = ? 
                  AND window_start = ?
                """;

        LocalDateTime blockedUntil = LocalDateTime.now()
                .plusSeconds(rateLimitConfig.getDefaultBlockSeconds());

        jdbcTemplate.update(sql, blockedUntil, clientKey, groupName, windowStart);
    }

    public int cleanupExpiredRecords() {
        String sql = "DELETE FROM rate_limits WHERE expires_at < NOW()";
        return jdbcTemplate.update(sql);
    }

    public Optional<RateLimitInfo> getRateLimitInfo(String clientKey, String groupName) {
        String sql = """
                SELECT request_count, blocked_until, window_start
                FROM rate_limits 
                WHERE client_key = ? 
                  AND endpoint_group = ?
                  AND window_start = ?
                """;

        LocalDateTime windowStart = getCurrentWindowStart();

        try {
            return Optional.of(jdbcTemplate.queryForObject(sql,
                    (rs, rowNum) -> new RateLimitInfo(
                            rs.getInt("request_count"),
                            rs.getTimestamp("blocked_until") != null ?
                                    rs.getTimestamp("blocked_until").toLocalDateTime() : null,
                            rs.getTimestamp("window_start").toLocalDateTime()
                    ),
                    clientKey, groupName, windowStart));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private LocalDateTime getCurrentWindowStart() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
    }

    public String getClientKey(String userId, String ip) {
        if (userId != null && !userId.isEmpty()) {
            return "user:" + userId;
        }
        return "ip:" + ip;
    }

    @Data
    @AllArgsConstructor
    public static class RateLimitInfo {
        private int requestCount;
        private LocalDateTime blockedUntil;
        private LocalDateTime windowStart;

        public boolean isBlocked() {
            return blockedUntil != null && blockedUntil.isAfter(LocalDateTime.now());
        }
    }

    private static class RateLimitRowMapper implements RowMapper<RateLimitRecord> {
        @Override
        public RateLimitRecord mapRow(ResultSet rs, int rowNum) throws SQLException {
            return new RateLimitRecord(
                    rs.getLong("id"),
                    rs.getString("client_key"),
                    rs.getString("endpoint_group"),
                    rs.getInt("request_count"),
                    rs.getTimestamp("window_start").toLocalDateTime(),
                    rs.getTimestamp("blocked_until") != null ?
                            rs.getTimestamp("blocked_until").toLocalDateTime() : null,
                    rs.getTimestamp("expires_at").toLocalDateTime()
            );
        }
    }

    @Data
    @AllArgsConstructor
    private static class RateLimitRecord {
        private Long id;
        private String clientKey;
        private String endpointGroup;
        private int requestCount;
        private LocalDateTime windowStart;
        private LocalDateTime blockedUntil;
        private LocalDateTime expiresAt;

        public boolean isBlocked() {
            return blockedUntil != null && blockedUntil.isAfter(LocalDateTime.now());
        }
    }
}