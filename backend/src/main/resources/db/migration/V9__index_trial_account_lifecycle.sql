ALTER TABLE t_user
    ADD KEY idx_user_trial_expiry (trial_expires_at, id);

ALTER TABLE trial_record_override
    ADD UNIQUE KEY uk_trial_override_copy (trial_user_id, record_type, copied_record_id);
