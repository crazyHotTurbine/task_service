package com.example.readwritereplica.service.impl;

import com.example.readwritereplica.model.dto.UserDto;
import com.example.readwritereplica.model.request.RegisterRequest;
import com.example.readwritereplica.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public boolean registerUser(RegisterRequest request) {
        if (userExists(request.getUsername())) {
            return false;
        }

        String encodedPassword = passwordEncoder.encode(request.getPassword());

        String sql = "INSERT INTO app_users (username, password) VALUES (?, ?)";

        KeyHolder keyHolder = new GeneratedKeyHolder();
        int rowsAffected = jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, request.getUsername());
            ps.setString(2, encodedPassword);
            return ps;
        }, keyHolder);

        if (rowsAffected > 0) {
            assignRole(request.getUsername(), "ROLE_USER");
            return true;
        }

        return false;
    }

    public boolean userExists(String username) {
        String sql = "SELECT COUNT(*) FROM app_users WHERE username = ?";
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, username);
        return count > 0;
    }

    @Transactional
    public void assignRole(String username, String role) {
        String sql = "INSERT INTO authorities (username, authority) VALUES (?, ?)";
        jdbcTemplate.update(sql, username, role);
    }

    public Optional<UserDto> getUserByUsername(String username) {
        String sql = "SELECT username, enabled FROM app_users WHERE username = ?";

        try {
            Map<String, Object> result = jdbcTemplate.queryForMap(sql, username);

            UserDto userDto =
                    new UserDto((String) result.get("username"),
                            (Boolean) result.get("enabled"));
            return Optional.of(userDto);
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    public List<Map<String, Object>> getUserRoles(String username) {
        String sql = "SELECT authority FROM user_roles WHERE username = ?";
        return jdbcTemplate.queryForList(sql, username);
    }

    @Transactional
    public boolean updatePassword(String username, String newPassword) {
        String encodedPassword = passwordEncoder.encode(newPassword);
        String sql = "UPDATE app_users SET password = ? WHERE username = ?";
        int rowsAffected = jdbcTemplate.update(sql, encodedPassword, username);
        return rowsAffected > 0;
    }

    @Transactional
    public boolean deleteUser(String username) {
        String sql = "DELETE FROM app_users WHERE username = ?";
        int rowsAffected = jdbcTemplate.update(sql, username);
        return rowsAffected > 0;
    }

    public List<Map<String, Object>> getAllUsers() {
        String sql = "SELECT username, enabled FROM app_users";
        return jdbcTemplate.queryForList(sql);
    }
}
