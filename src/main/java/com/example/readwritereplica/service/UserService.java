package com.example.readwritereplica.service;

import com.example.readwritereplica.model.dto.UserDto;
import com.example.readwritereplica.model.request.RegisterRequest;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface UserService {
    boolean registerUser(RegisterRequest request);

    boolean userExists(String username);

    void assignRole(String username, String role);

    Optional<UserDto> getUserByUsername(String username);

    List<Map<String, Object>> getUserRoles(String username);

    boolean updatePassword(String username, String newPassword);

    boolean deleteUser(String username);

    List<Map<String, Object>> getAllUsers();
}
