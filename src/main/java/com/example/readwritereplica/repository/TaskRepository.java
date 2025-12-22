package com.example.readwritereplica.repository;

import com.example.readwritereplica.exception.TaskCreateException;
import com.example.readwritereplica.exception.TaskNotFoundException;
import com.example.readwritereplica.mapper.TaskRowMapper;
import com.example.readwritereplica.model.response.TaskResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.stream.Collectors;

import static com.example.readwritereplica.service.impl.TaskMoveServiceImpl.GAP;

@Repository
@RequiredArgsConstructor
public class TaskRepository {

    private static final long ADVISORY_LOCK_KEY = 123456L;


    private static final String GET_KEYSET_PAGINATION = """
            SELECT id, name, position
            FROM tasks
            WHERE id > ? AND deleted = FALSE
            ORDER BY id ASC
            LIMIT ?
            """;

    private static final String DELETE = """
            DELETE FROM tasks
            WHERE ctid IN (
                SELECT ctid FROM tasks 
                WHERE AND deleted = FALSE
                TABLESAMPLE SYSTEM (0.01)
                LIMIT ?
                FOR UPDATE SKIP LOCKED
            )
            """;

    private static final String GET_BY_ID = """
            SELECT id, name, position FROM tasks WHERE id = ? AND deleted = FALSE
            """;

    private static final String GET_BY_IDS = """
            SELECT id, name, position FROM tasks WHERE id IN (%s) AND deleted = FALSE
            """;

    private static final String CREATE_TASK = """
            WITH lock_check AS (
                SELECT pg_try_advisory_xact_lock(?) as lock_acquired
            ),
            new_position AS (
                SELECT 
                    CASE 
                        WHEN lc.lock_acquired THEN 
                            COALESCE((SELECT MAX(position) + ? FROM tasks WHERE deleted = FALSE), ?)
                        ELSE NULL
                    END as pos
                FROM lock_check lc
            )
            INSERT INTO tasks (name, position, version, deleted)
            SELECT ?, np.pos, 1, FALSE
            FROM new_position np
            WHERE np.pos IS NOT NULL
            RETURNING id
            """;

    private static final String UPDATE_TASK = """
            UPDATE tasks SET name = ?
            WHERE id = ?
            """;

    private static final String MARK_DELETE = """
            UPDATE tasks SET deleted = TRUE 
            WHERE id = ?
            """;

    private final JdbcTemplate jdbcTemplate;
    private final TaskRowMapper taskRowMapper;

    public List<TaskResponse> findWithPagination(final Long lastId, int size) {
        return jdbcTemplate.query(GET_KEYSET_PAGINATION, taskRowMapper, lastId == null ? 0 : lastId, size);
    }

    public int clean(int batchSize) {
        return jdbcTemplate.update(DELETE, batchSize);
    }

    public List<TaskResponse> findByIds(final List<Long> ids) {

        String ids_string = ids.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(", "));

        String sql = String.format(GET_BY_IDS, ids_string);
        return jdbcTemplate.query(sql, taskRowMapper);
    }

    public Long create(String taskName) {
        try {
            List<Long> result = jdbcTemplate.query(CREATE_TASK,
                    (rs, rowNum) -> rs.getLong(1),
                    ADVISORY_LOCK_KEY,
                    GAP,
                    GAP,
                    taskName.trim()
            );

            if (result.isEmpty()) {
                throw new TaskCreateException("Failed to create task");
            }

            return result.getFirst();

        } catch (DataAccessException ex) {
            throw new TaskCreateException(String.format("Task did not create, msg: %s", ex.getMessage()));
        }
    }

    public TaskResponse findById(long taskId) {
        try {
            return jdbcTemplate.queryForObject(GET_BY_ID, taskRowMapper, taskId);
        } catch (DataAccessException ex) {
            throw new TaskNotFoundException(String.format("Task id: %s not found! msg: %s", taskId, ex.getMessage()));
        }
    }

    public int delete(Long taskId) {
        return jdbcTemplate.update(MARK_DELETE, taskId);
    }

    public int update(final String name, final Long taskId) {
        return jdbcTemplate.update(UPDATE_TASK, name, taskId);
    }
}