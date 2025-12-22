package com.example.readwritereplica.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;

import java.util.List;
import java.util.Map;

@Data
@Configuration
@ConfigurationProperties(prefix = "rate-limits")
@PropertySource(value = "classpath:rate-limit.yml", factory = YamlPropertySourceFactory.class)
public class RateLimitConfig {

    private int defaultBlockSeconds = 30;
    private int ttlHours = 24;
    private int windowSizeMinutes = 1;
    private Map<String, EndpointGroup> groups;

    @Data
    public static class EndpointGroup {
        private List<String> patterns;
        private int limit;
        private String description;
    }

    // Находим группу для пути
    public String findGroupForPath(String path) {
        return groups.entrySet().stream()
                .filter(entry -> matchesPath(path, entry.getValue().getPatterns()))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
    }

    public EndpointGroup getGroupConfig(String groupName) {
        return groups.get(groupName);
    }

    private boolean matchesPath(String path, List<String> patterns) {
        return patterns.stream().anyMatch(pattern -> {
            if (pattern.endsWith("/**")) {
                String prefix = pattern.substring(0, pattern.length() - 3);
                return path.startsWith(prefix);
            }
            return path.equals(pattern);
        });
    }
}
