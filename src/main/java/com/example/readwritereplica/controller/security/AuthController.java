package com.example.readwritereplica.controller.security;

import com.example.readwritereplica.model.request.AuthRequest;
import com.example.readwritereplica.model.request.RegisterRequest;
import com.example.readwritereplica.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final UserService userService;

    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest request) {
        if (userService.registerUser(request)) {
            Map<String, String> response = new HashMap<>();
            response.put("message", "User registered successfully");
            response.put("name", request.getUsername());
            return ResponseEntity.ok(response);
        } else {
            return ResponseEntity.badRequest().body("Username already exists");
        }
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody AuthRequest request) {
        try {
            UsernamePasswordAuthenticationToken authenticationToken =
                    new UsernamePasswordAuthenticationToken(
                            request.getUsername(),
                            request.getPassword()
                    );

            Authentication authentication = authenticationManager.authenticate(authenticationToken);

            SecurityContextHolder.getContext().setAuthentication(authentication);

            List<String> roles = authentication.getAuthorities().stream()
                    .map(grantedAuthority -> {
                        String authority = grantedAuthority.getAuthority();
                        if (authority.startsWith("ROLE_")) {
                            return authority.substring(5);
                        }
                        return authority;
                    })
                    .collect(Collectors.toList());

            // Создаем ответ
            Map<String, Object> response = new HashMap<>();
            response.put("message", "Login successful");
            response.put("username", request.getUsername());
            response.put("roles", roles);
            response.put("authenticated", true);

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            Map<String, String> errorResponse = new HashMap<>();
            errorResponse.put("error", "Authentication failed");
            errorResponse.put("message", e.getMessage());
            errorResponse.put("status", "400");

            return ResponseEntity.badRequest().body(errorResponse);
        }
    }
}