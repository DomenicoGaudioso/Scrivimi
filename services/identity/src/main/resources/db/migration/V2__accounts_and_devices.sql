CREATE TABLE accounts (
    id UUID PRIMARY KEY,
    username VARCHAR(32) NOT NULL,
    display_name VARCHAR(80) NOT NULL,
    phone_ciphertext TEXT NOT NULL,
    phone_key CHAR(64) NOT NULL UNIQUE,
    phone_discoverable BOOLEAN NOT NULL DEFAULT FALSE,
    session_token_hash CHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    deleted_at TIMESTAMPTZ NULL
);

CREATE UNIQUE INDEX idx_accounts_username_unique ON accounts (LOWER(username));
CREATE INDEX idx_accounts_phone_key ON accounts (phone_key) WHERE deleted_at IS NULL;

CREATE TABLE devices (
    account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    device_id UUID NOT NULL,
    identity_key TEXT NOT NULL,
    signed_pre_key TEXT NOT NULL,
    signed_pre_key_signature TEXT NOT NULL,
    one_time_pre_keys JSONB NOT NULL,
    onion_address VARCHAR(62) NULL,
    descriptor_signature TEXT NULL,
    descriptor_published_at TIMESTAMPTZ NULL,
    PRIMARY KEY (account_id, device_id)
);
