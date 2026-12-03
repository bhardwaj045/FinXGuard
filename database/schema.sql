CREATE TABLE IF NOT EXISTS app_users (
    id VARCHAR(36) PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    email VARCHAR(320) NOT NULL UNIQUE,
    password_hash VARCHAR(100),
    role VARCHAR(16) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    supabase_user_id VARCHAR(128) UNIQUE
);

CREATE TABLE IF NOT EXISTS auth_sessions (
    token_hash VARCHAR(64) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    FOREIGN KEY (user_id) REFERENCES app_users(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS password_reset_tokens (
    token VARCHAR(100) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    FOREIGN KEY (user_id) REFERENCES app_users(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS transactions (
    id BIGSERIAL PRIMARY KEY,
    transaction_id VARCHAR(100) UNIQUE NOT NULL,
    user_id VARCHAR(100) NOT NULL,
    card_id VARCHAR(100),
    amount NUMERIC(12,2) NOT NULL,
    currency VARCHAR(10) DEFAULT 'INR',
    merchant_id VARCHAR(100),
    merchant_category VARCHAR(100),
    country VARCHAR(50),
    city VARCHAR(50),
    device_id VARCHAR(100),
    ip_address VARCHAR(50),
    channel VARCHAR(20),
    transaction_time TIMESTAMP NOT NULL,
    fraud_probability DOUBLE PRECISION,
    rule_flag BOOLEAN DEFAULT FALSE,
    rule_score INT DEFAULT 0,
    risk_score INT DEFAULT 0,
    status VARCHAR(20) NOT NULL,
    decision VARCHAR(20) NOT NULL,
    decision_reasons TEXT,
    model_version VARCHAR(20) DEFAULT 'v1',
    processed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_transactions_user_id ON transactions (user_id);
CREATE INDEX IF NOT EXISTS idx_transactions_decision ON transactions (decision);
CREATE INDEX IF NOT EXISTS idx_transactions_time ON transactions (transaction_time DESC);

CREATE TABLE IF NOT EXISTS fraud_feedback (
    id BIGSERIAL PRIMARY KEY,
    transaction_id VARCHAR(100) UNIQUE NOT NULL,
    predicted_decision VARCHAR(20) NOT NULL,
    actual_fraud BOOLEAN NOT NULL,
    feedback_source VARCHAR(50) DEFAULT 'USER',
    feedback_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS system_config (
    id INT PRIMARY KEY,
    ml_fraud_threshold DOUBLE PRECISION NOT NULL DEFAULT 0.90,
    amount_anomaly_multiplier DOUBLE PRECISION NOT NULL DEFAULT 15.0,
    min_user_history INT NOT NULL DEFAULT 3,
    velocity_threshold INT NOT NULL DEFAULT 5,
    velocity_window INT NOT NULL DEFAULT 60,
    updated_by VARCHAR(320),
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);