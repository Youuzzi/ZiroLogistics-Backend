-- Separate, privacy-preserving SaaS platform operator login throttle storage.
-- Platform throttle state and HMAC namespace must never share tenant WMS buckets.
-- V1-V36 are immutable; this migration is additive.

SET NAMES utf8mb4;
SET time_zone = '+00:00';

CREATE TABLE platform_login_throttle_buckets (
    id BIGINT NOT NULL AUTO_INCREMENT,
    bucket_type VARCHAR(16) NOT NULL,
    key_version SMALLINT UNSIGNED NOT NULL,
    bucket_key_hash BINARY(32) NOT NULL,
    window_started_at DATETIME(6) NOT NULL,
    attempt_count INT UNSIGNED NOT NULL DEFAULT 0,
    blocked_until DATETIME(6) DEFAULT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_platform_login_throttle_bucket_window
        (bucket_type, key_version, bucket_key_hash, window_started_at),
    KEY idx_platform_login_throttle_account_cooldown
        (bucket_type, key_version, bucket_key_hash, blocked_until),
    KEY idx_platform_login_throttle_cleanup
        (window_started_at, blocked_until),
    CONSTRAINT chk_platform_login_throttle_bucket_type
        CHECK (bucket_type IN ('ACCOUNT', 'SOURCE')),
    CONSTRAINT chk_platform_login_throttle_key_version
        CHECK (key_version > 0),
    CONSTRAINT chk_platform_login_throttle_source_not_blocked
        CHECK (bucket_type = 'ACCOUNT' OR blocked_until IS NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
