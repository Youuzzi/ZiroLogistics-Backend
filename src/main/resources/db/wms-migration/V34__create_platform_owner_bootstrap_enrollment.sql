-- One-time first Platform Owner enrollment. This schema does not create an operator,
-- assign a role, expose an endpoint, or contain plaintext enrollment credentials.
CREATE TABLE platform_owner_bootstrap_state (
  id TINYINT UNSIGNED NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'NOT_STARTED',
  enrollment_email VARCHAR(255) DEFAULT NULL,
  enrollment_full_name VARCHAR(160) DEFAULT NULL,
  token_digest BINARY(32) DEFAULT NULL,
  digest_key_version SMALLINT UNSIGNED DEFAULT NULL,
  token_expires_at DATETIME(6) DEFAULT NULL,
  enrollment_started_at DATETIME(6) DEFAULT NULL,
  completed_at DATETIME(6) DEFAULT NULL,
  completed_operator_id BIGINT DEFAULT NULL,
  version BIGINT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(6) NOT NULL DEFAULT UTC_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT UTC_TIMESTAMP(6) ON UPDATE UTC_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_platform_owner_bootstrap_token_digest (token_digest),
  UNIQUE KEY uk_platform_owner_bootstrap_completed_operator (completed_operator_id),
  CONSTRAINT chk_platform_owner_bootstrap_singleton CHECK (id = 1),
  CONSTRAINT chk_platform_owner_bootstrap_status CHECK (
    status IN ('NOT_STARTED', 'ENROLLMENT_PENDING', 'COMPLETED')
  ),
  CONSTRAINT chk_platform_owner_bootstrap_state CHECK (
    (status = 'NOT_STARTED' AND enrollment_email IS NULL AND enrollment_full_name IS NULL
      AND token_digest IS NULL AND digest_key_version IS NULL AND token_expires_at IS NULL
      AND enrollment_started_at IS NULL AND completed_at IS NULL AND completed_operator_id IS NULL)
    OR
    (status = 'ENROLLMENT_PENDING' AND enrollment_email IS NOT NULL AND enrollment_full_name IS NOT NULL
      AND token_digest IS NOT NULL AND digest_key_version > 0 AND token_expires_at IS NOT NULL
      AND enrollment_started_at IS NOT NULL AND completed_at IS NULL AND completed_operator_id IS NULL)
    OR
    (status = 'COMPLETED' AND enrollment_email IS NOT NULL AND enrollment_full_name IS NOT NULL
      AND token_digest IS NULL AND digest_key_version IS NULL AND token_expires_at IS NULL
      AND enrollment_started_at IS NOT NULL AND completed_at IS NOT NULL AND completed_operator_id IS NOT NULL)
  ),
  CONSTRAINT fk_platform_owner_bootstrap_operator
    FOREIGN KEY (completed_operator_id) REFERENCES platform_operators (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO platform_owner_bootstrap_state (id, status) VALUES (1, 'NOT_STARTED');

-- Encrypted email payload only; bearer enrollment tokens must never be stored in plaintext.
CREATE TABLE platform_identity_email_outbox (
  id BIGINT NOT NULL AUTO_INCREMENT,
  public_id CHAR(36) NOT NULL,
  message_type VARCHAR(40) NOT NULL,
  recipient_email VARCHAR(255) NOT NULL,
  payload_ciphertext VARBINARY(8192) NOT NULL,
  payload_nonce VARBINARY(12) NOT NULL,
  encryption_key_version SMALLINT UNSIGNED NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  attempt_count INT UNSIGNED NOT NULL DEFAULT 0,
  available_at DATETIME(6) NOT NULL,
  locked_at DATETIME(6) DEFAULT NULL,
  sent_at DATETIME(6) DEFAULT NULL,
  last_error_code VARCHAR(80) DEFAULT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT UTC_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT UTC_TIMESTAMP(6) ON UPDATE UTC_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_platform_identity_email_outbox_public_id (public_id),
  KEY idx_platform_identity_email_outbox_claim (status, available_at, id),
  CONSTRAINT chk_platform_identity_email_outbox_type
    CHECK (message_type IN ('OWNER_ENROLLMENT')),
  CONSTRAINT chk_platform_identity_email_outbox_status
    CHECK (status IN ('PENDING', 'PROCESSING', 'SENT', 'DEAD_LETTER')),
  CONSTRAINT chk_platform_identity_email_outbox_nonce
    CHECK (OCTET_LENGTH(payload_nonce) = 12),
  CONSTRAINT chk_platform_identity_email_outbox_key_version
    CHECK (encryption_key_version > 0),
  CONSTRAINT chk_platform_identity_email_outbox_state
    CHECK (
      (status = 'PROCESSING' AND locked_at IS NOT NULL AND sent_at IS NULL)
      OR (status = 'SENT' AND locked_at IS NULL AND sent_at IS NOT NULL)
      OR (status IN ('PENDING', 'DEAD_LETTER') AND locked_at IS NULL AND sent_at IS NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
