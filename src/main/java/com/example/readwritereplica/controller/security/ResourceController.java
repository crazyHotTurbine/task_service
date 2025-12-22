package com.example.readwritereplica.controller.security;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ResourceController {

    @GetMapping("/hello")
    public String hello() {
        return "Hello from secured endpoint!";
    }

    @GetMapping("/user/info")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public String userInfo() {
        return "This is user information";
    }

    @GetMapping("/admin/info")
    @PreAuthorize("hasRole('ADMIN')")
    public String adminInfo() {
        return "This is admin information";
    }
}