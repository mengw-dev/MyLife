CREATE TABLE trial_record_override (
                                       trial_user_id      BIGINT     NOT NULL     COMMENT '体验用户 ID',
                                       record_type        VARCHAR(5) NOT NULL     COMMENT '记录类型：diary、study、event',
                                       template_record_id BIGINT     NOT NULL     COMMENT '模板记录 ID',
                                       copied_record_id   BIGINT     DEFAULT NULL COMMENT '副本记录 ID，NULL 表示隐藏模板记录',
                                       PRIMARY KEY (trial_user_id, record_type, template_record_id),
                                       CONSTRAINT fk_trial_record_override_user
                                           FOREIGN KEY (trial_user_id) REFERENCES t_user (id) ON DELETE CASCADE,
                                       CONSTRAINT chk_trial_record_override_type
                                           CHECK (record_type IN ('diary', 'study', 'event'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
    COMMENT = '体验用户对模板记录的覆盖';