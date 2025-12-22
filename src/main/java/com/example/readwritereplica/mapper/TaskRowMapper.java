package com.example.readwritereplica.mapper;

import com.example.readwritereplica.model.response.TaskResponse;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;

@Component
public class TaskRowMapper implements RowMapper<TaskResponse> {

    @Override
    public TaskResponse mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new TaskResponse(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getLong("position")
        );
    }
}