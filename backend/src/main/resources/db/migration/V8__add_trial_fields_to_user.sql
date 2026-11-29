ALTER TABLE t_user
    ADD COLUMN trial_template_user_id BIGINT DEFAULT NULL COMMENT '体验使用的模板账号 ID',
    ADD COLUMN trial_expires_at DATETIME(3) DEFAULT NULL COMMENT '体验到期时间（UTC）',
    ADD CONSTRAINT chk_user_trial_fields CHECK (
        (trial_template_user_id IS NULL AND trial_expires_at IS NULL)
            OR (trial_template_user_id IS NOT NULL AND trial_expires_at IS NOT NULL)
        );