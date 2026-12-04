-- Таблица JWT-сессий.
-- При ddl-auto=update таблица создаётся автоматически.
-- Структура таблицы и её ограничения.
CREATE TABLE IF NOT EXISTS user_sessions (
    id UUID PRIMARY KEY,
    username VARCHAR(50) NOT NULL,
    device_id VARCHAR(120),
    access_token TEXT NOT NULL,
    refresh_token TEXT NOT NULL UNIQUE,
    access_token_expiry TIMESTAMPTZ NOT NULL,
    refresh_token_expiry TIMESTAMPTZ NOT NULL,
    status VARCHAR(10) NOT NULL CHECK (status IN ('ACTIVE', 'USED', 'REVOKED'))
);

CREATE INDEX IF NOT EXISTS idx_user_sessions_username ON user_sessions (username);
