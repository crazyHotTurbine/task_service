package com.example.readwritereplica.config;

import com.example.readwritereplica.service.RateLimitService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitService rateLimitService;
    private final RateLimitConfig rateLimitConfig;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws IOException, ServletException {

        if (shouldSkipRateLimit(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientKey = getClientKey(request);
        String requestPath = request.getRequestURI();

        boolean allowed = rateLimitService.checkRateLimit(clientKey, requestPath);

        if (!allowed) {
            sendRateLimitExceeded(response, clientKey, requestPath);
            return;
        }

        addRateLimitHeaders(response, clientKey, requestPath);

        filterChain.doFilter(request, response);
    }

    private String getClientKey(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String userId = null;

        if (auth != null && auth.isAuthenticated()) {
            String name = auth.getName();
            if (!"anonymousUser".equals(name)) {
                userId = name;
            }
        }

        String ip = getClientIp(request);

        return rateLimitService.getClientKey(userId, ip);
    }

    private String getClientIp(HttpServletRequest request) {
        String[] headers = {"X-Forwarded-For", "Proxy-Client-IP",
                "WL-Proxy-Client-IP", "HTTP_CLIENT_IP",
                "HTTP_X_FORWARDED_FOR"};

        for (String header : headers) {
            String ip = request.getHeader(header);
            if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
                return ip.split(",")[0].trim();
            }
        }

        return request.getRemoteAddr();
    }

    private boolean shouldSkipRateLimit(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();

        if ("OPTIONS".equals(method)) {
            return true;
        }

        if (path.contains("/actuator/health") ||
                path.contains("/favicon.ico") ||
                path.contains("/error")) {
            return true;
        }

        String group = rateLimitConfig.findGroupForPath(path);
        return group == null;
    }

    private void sendRateLimitExceeded(HttpServletResponse response,
                                       String clientKey, String path) throws IOException {

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType("application/json");
        response.setHeader("Retry-After",
                String.valueOf(rateLimitConfig.getDefaultBlockSeconds()));

        String group = rateLimitConfig.findGroupForPath(path);
        String message = group != null ?
                String.format("Rate limit exceeded for group '%s'", group) :
                "Rate limit exceeded";

        response.getWriter().write(String.format(
                "{\"error\": \"rate_limit_exceeded\", " +
                        "\"message\": \"%s\", " +
                        "\"client_key\": \"%s\", " +
                        "\"retry_after_seconds\": %d}",
                message, clientKey, rateLimitConfig.getDefaultBlockSeconds()
        ));
    }

    private void addRateLimitHeaders(HttpServletResponse response,
                                     String clientKey,
                                     String path) {

        String group = rateLimitConfig.findGroupForPath(path);
        if (group == null) return;

        RateLimitConfig.EndpointGroup config = rateLimitConfig.getGroupConfig(group);
        if (config == null) return;

        var infoOpt = rateLimitService.getRateLimitInfo(clientKey, group);
        if (infoOpt.isEmpty()) return;

        var info = infoOpt.get();
        int remaining = Math.max(0, config.getLimit() - info.getRequestCount());

        response.setHeader("X-RateLimit-Limit", String.valueOf(config.getLimit()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(remaining));
        response.setHeader("X-RateLimit-Group", group);

        if (info.isBlocked()) {
            long secondsRemaining = java.time.Duration.between(
                    java.time.LocalDateTime.now(), info.getBlockedUntil()
            ).getSeconds();
            response.setHeader("X-RateLimit-Blocked", "true");
            response.setHeader("X-RateLimit-Reset", String.valueOf(secondsRemaining));
        }
    }
}