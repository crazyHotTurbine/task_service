package com.example.readwritereplica.controller.security;

import com.example.readwritereplica.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminController {

    private final UserService userService;

    @GetMapping("/users")
    public ResponseEntity<?> getAllUsers() {
        return ResponseEntity.ok(userService.getAllUsers());
    }

    @PostMapping("/users/{username}/role")
    public ResponseEntity<?> assignRole(
            @PathVariable String username,
            @RequestBody Map<String, String> request) {

        String role = request.get("role");
        if (role == null || !role.startsWith("ROLE_")) {
            return ResponseEntity.badRequest().body("Invalid role format. Role should start with 'ROLE_'");
        }

        userService.assignRole(username, role);

        Map<String, String> response = new HashMap<>();
        response.put("message", "Role assigned successfully");
        response.put("username", username);
        response.put("role", role);

        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/users/{username}")
    public ResponseEntity<?> deleteUser(@PathVariable String username) {
        boolean deleted = userService.deleteUser(username);

        if (deleted) {
            Map<String, String> response = new HashMap<>();
            response.put("message", "User deleted successfully");
            response.put("username", username);
            return ResponseEntity.ok(response);
        }

        return ResponseEntity.notFound().build();
    }
}