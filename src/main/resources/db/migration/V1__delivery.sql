CREATE TABLE smtp_profile (
    id UUID PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    host VARCHAR(255) NOT NULL,
    port INTEGER NOT NULL CHECK (port BETWEEN 1 AND 65535),
    username VARCHAR(255),
    password_encrypted TEXT,
    auth_enabled BOOLEAN NOT NULL DEFAULT true,
    encryption_type VARCHAR(20) NOT NULL CHECK (encryption_type IN ('STARTTLS','SSL_TLS')),
    sender_email VARCHAR(255) NOT NULL,
    sender_name VARCHAR(150),
    reply_to VARCHAR(255),
    is_active BOOLEAN NOT NULL DEFAULT true,
    is_default BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (NOT is_default OR is_active),
    CHECK (CASE WHEN auth_enabled THEN
        username IS NOT NULL AND length(username)>0 AND password_encrypted IS NOT NULL
        AND length(password_encrypted)>=40
        ELSE username IS NULL AND password_encrypted IS NULL END)
);
CREATE UNIQUE INDEX single_active_default ON smtp_profile (is_default) WHERE is_active AND is_default;

CREATE TABLE hook_receipt (
    event_id VARCHAR(128) PRIMARY KEY,
    state VARCHAR(10) NOT NULL CHECK (state IN ('claimed','sent','failed')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX receipt_time ON hook_receipt(created_at);
