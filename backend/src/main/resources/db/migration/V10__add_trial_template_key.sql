ALTER TABLE t_user
    ADD COLUMN trial_template_key VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin
        DEFAULT NULL COMMENT '内置体验模板的唯一标识',
    ADD CONSTRAINT uk_user_trial_template_key UNIQUE (trial_template_key),
    ADD CONSTRAINT chk_user_trial_template_key CHECK (
        trial_template_key IS NULL OR trial_template_user_id IS NULL
    );
