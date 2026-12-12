CREATE TABLE otp_challenges (
    id UUID PRIMARY KEY,
    phone_key CHAR(64) NOT NULL,
    code_hash CHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    consumed_at TIMESTAMPTZ NULL
);

CREATE INDEX idx_otp_phone_created ON otp_challenges (phone_key, created_at DESC);

CREATE TABLE registration_tokens (
    token_hash CHAR(64) PRIMARY KEY,
    phone_key CHAR(64) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ NULL
);
