-- Persist the highest accepted RFC 6238 time-step per platform operator.
-- Application writes must use a conditional monotonic update so concurrent requests
-- cannot accept the same code or move the replay watermark backwards.
ALTER TABLE platform_operator_mfa_credentials
  ADD COLUMN last_accepted_time_step BIGINT UNSIGNED DEFAULT NULL
    AFTER last_used_at,
  ADD CONSTRAINT chk_platform_operator_mfa_replay_requires_enrollment
    CHECK (last_accepted_time_step IS NULL OR enrolled_at IS NOT NULL);
