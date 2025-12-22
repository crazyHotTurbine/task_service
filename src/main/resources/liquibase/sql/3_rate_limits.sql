-- Таблица rate_limits
CREATE TABLE IF NOT EXISTS rate_limits (
                                           id BIGSERIAL PRIMARY KEY,
                                           client_key VARCHAR(500) NOT NULL,
    endpoint_group VARCHAR(100) NOT NULL, -- 'read', 'write', 'auth'
    request_count INTEGER DEFAULT 0,
    window_start TIMESTAMP NOT NULL, -- начало минутного окна
    blocked_until TIMESTAMP NULL,
    expires_at TIMESTAMP NOT NULL, -- для TTL
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT unique_client_group_window UNIQUE (client_key, endpoint_group, window_start)
    );

CREATE INDEX IF NOT EXISTS idx_rate_limits_client ON rate_limits(client_key);
CREATE INDEX IF NOT EXISTS idx_rate_limits_group ON rate_limits(endpoint_group);
CREATE INDEX IF NOT EXISTS idx_rate_limits_window ON rate_limits(window_start);
CREATE INDEX IF NOT EXISTS idx_rate_limits_expires ON rate_limits(expires_at);
CREATE INDEX IF NOT EXISTS idx_rate_limits_blocked ON rate_limits(blocked_until);
