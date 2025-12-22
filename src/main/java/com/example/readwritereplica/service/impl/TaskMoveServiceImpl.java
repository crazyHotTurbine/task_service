package com.example.readwritereplica.service.impl;

import com.example.readwritereplica.exception.AdvisoryLockException;
import com.example.readwritereplica.exception.OptimisticLockException;
import com.example.readwritereplica.model.response.TaskMoveResponse;
import com.example.readwritereplica.service.TaskMoveService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class TaskMoveServiceImpl implements TaskMoveService {
    public static final long GAP = 1_000_000L;
    private static final long LOCK_RANGE = 1_000_000L;
    private static final int MIN_GAP_FOR_NORMALIZATION = 10;
    private static final int MAX_RETRIES = 3;
    private static final int[] RETRY_DELAYS = {0, 50, 150};

    private final JdbcTemplate jdbcTemplate;

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public TaskMoveResponse move(Long taskId, Long afterTaskId) {
        for (int attempt = 0; attempt < MAX_RETRIES; attempt++) {
            try {
                if (attempt > 0) {
                    Thread.sleep(RETRY_DELAYS[attempt]);
                }

                TaskMoveResponse result = attemptMove(taskId, afterTaskId);
                if (result != null && result.isSuccess()) {
                    return result;
                }

            } catch (OptimisticLockException e) {
                continue;
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
        }

        return TaskMoveResponse.conflict(taskId, RETRY_DELAYS[MAX_RETRIES - 1]);
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public TaskMoveResponse attemptMove(Long taskId, Long afterTaskId) {
        Long newPosition = calculateNewPosition(taskId, afterTaskId);

        Long lockKey = newPosition / LOCK_RANGE;
        List<Boolean> lockResults = jdbcTemplate.query(
                "SELECT pg_try_advisory_xact_lock(?)",
                (rs, rowNum) -> rs.getBoolean(1),
                lockKey);

        if (lockResults.isEmpty() || !lockResults.get(0)) {
            throw new AdvisoryLockException("Cannot acquire advisory lock for range " + lockKey);
        }

        lockNeighbors(taskId, afterTaskId);

        if (afterTaskId != null) {
            checkAndNormalizeIfNeeded(afterTaskId);
        }

        Long newVersion = updateTaskPosition(taskId, newPosition);

        return TaskMoveResponse.success(taskId, newPosition, newVersion);
    }

    private Long calculateNewPosition(Long taskId, Long afterTaskId) {
        List<Integer> taskExists = jdbcTemplate.query(
                "SELECT 1 FROM tasks WHERE id = ? AND deleted = FALSE",
                (rs, rowNum) -> 1,
                taskId);

        if (taskExists.isEmpty()) {
            throw new IllegalArgumentException("Task not found: " + taskId);
        }

        if (taskId.equals(afterTaskId)) {
            throw new IllegalArgumentException("Cannot move task after itself");
        }

        if (afterTaskId != null) {
            List<Integer> afterTaskExists = jdbcTemplate.query(
                    "SELECT 1 FROM tasks WHERE id = ? AND deleted = FALSE",
                    (rs, rowNum) -> 1,
                    afterTaskId);

            if (afterTaskExists.isEmpty()) {
                throw new IllegalArgumentException("After-task not found: " + afterTaskId);
            }
        }

        if (afterTaskId == null) {
            List<Long> firstPositions = jdbcTemplate.query(
                    "SELECT position FROM tasks WHERE deleted = FALSE ORDER BY position, id LIMIT 1",
                    (rs, rowNum) -> rs.getLong(1));

            if (firstPositions.isEmpty()) {
                return GAP; // Таблица пуста
            }

            return firstPositions.get(0) / 2;
        }

        String sql = """
                WITH prev_task AS (
                    SELECT position FROM tasks WHERE id = ? AND deleted = FALSE
                ),
                next_task AS (
                    SELECT t.position 
                    FROM tasks t 
                    WHERE t.deleted = FALSE 
                      AND t.position > (SELECT position FROM prev_task)
                    ORDER BY t.position, t.id 
                    LIMIT 1
                )
                SELECT 
                    CASE 
                        WHEN nt.position IS NULL 
                        THEN pt.position + ?
                        ELSE (pt.position + nt.position) / 2
                    END as new_position
                FROM prev_task pt
                LEFT JOIN next_task nt ON true
                """;

        List<Long> positions = jdbcTemplate.query(sql,
                (rs, rowNum) -> rs.getLong(1),
                afterTaskId, GAP);

        if (positions.isEmpty()) {
            throw new IllegalStateException("Failed to calculate new position");
        }

        return positions.getFirst();
    }

    private void lockNeighbors(Long taskId, Long afterTaskId) {
        if (afterTaskId == null) {
            String sql = """
                    SELECT id FROM tasks 
                    WHERE deleted = FALSE 
                      AND (id = ? OR id IN (
                        SELECT id FROM tasks WHERE deleted = FALSE 
                        ORDER BY position, id LIMIT 1
                      ))
                    FOR UPDATE
                    """;
            jdbcTemplate.query(sql, rs -> {
            }, taskId);

        } else {
            String lockCurrentAndAfter = """
                    SELECT id FROM tasks 
                    WHERE deleted = FALSE AND id IN (?, ?)
                    FOR UPDATE
                    """;
            jdbcTemplate.query(lockCurrentAndAfter, rs -> {
            }, taskId, afterTaskId);

            String lockNextAfter = """
                    SELECT t.id 
                    FROM tasks t 
                    WHERE t.deleted = FALSE 
                      AND t.position > (
                        SELECT position FROM tasks WHERE id = ? AND deleted = FALSE
                      )
                    ORDER BY t.position, t.id 
                    LIMIT 1
                    FOR UPDATE
                    """;
            jdbcTemplate.query(lockNextAfter, rs -> {
            }, afterTaskId);
        }
    }

    private void checkAndNormalizeIfNeeded(Long afterTaskId) {
        String findGapSql = """
                WITH prev_task AS (
                    SELECT position FROM tasks WHERE id = ? AND deleted = FALSE
                ),
                next_task AS (
                    SELECT t.position 
                    FROM tasks t 
                    WHERE t.deleted = FALSE 
                      AND t.position > (SELECT position FROM prev_task)
                    ORDER BY t.position, t.id 
                    LIMIT 1
                )
                SELECT pt.position as prev_pos, nt.position as next_pos
                FROM prev_task pt
                LEFT JOIN next_task nt ON true
                """;

        List<Map<String, Object>> results = jdbcTemplate.query(findGapSql,
                (rs, rowNum) -> {
                    Map<String, Object> row = new HashMap<>();
                    row.put("prev_pos", rs.getLong("prev_pos"));
                    row.put("next_pos", rs.getObject("next_pos")); // Может быть null
                    return row;
                },
                afterTaskId);

        if (results.isEmpty()) {
            return;
        }

        Map<String, Object> result = results.getFirst();
        Long prevPosition = (Long) result.get("prev_pos");
        Long nextPosition = (Long) result.get("next_pos");

        if (nextPosition != null && (nextPosition - prevPosition) <= MIN_GAP_FOR_NORMALIZATION) {
            normalizeRange(prevPosition, nextPosition);
        }
    }

    private void normalizeRange(Long startPosition, Long endPosition) {
        String lockRangeSql = """
                SELECT id FROM tasks 
                WHERE deleted = FALSE 
                  AND position BETWEEN ? AND ?
                ORDER BY position, id 
                FOR UPDATE
                """;

        jdbcTemplate.query(lockRangeSql, rs -> {
        }, startPosition, endPosition);

        String normalizeSql = """
                WITH tasks_in_range AS (
                    SELECT id, ROW_NUMBER() OVER (ORDER BY position, id) as rn
                    FROM tasks 
                    WHERE deleted = FALSE 
                      AND position BETWEEN ? AND ?
                    ORDER BY position, id
                )
                UPDATE tasks t
                SET position = ? + (tr.rn * ?),
                    version = version + 1
                FROM tasks_in_range tr
                WHERE t.id = tr.id
                """;

        jdbcTemplate.update(normalizeSql,
                startPosition, endPosition,
                startPosition, GAP);
    }

    private Long updateTaskPosition(Long taskId, Long newPosition) {
        String sql = """
                UPDATE tasks 
                SET position = ?, version = version + 1
                WHERE id = ? AND deleted = FALSE
                RETURNING version
                """;

        List<Long> versions = jdbcTemplate.query(sql,
                (rs, rowNum) -> rs.getLong(1),
                newPosition, taskId);

        if (versions.isEmpty()) {
            throw new OptimisticLockException("Task not found or version mismatch: " + taskId);
        }

        return versions.getFirst();
    }
}